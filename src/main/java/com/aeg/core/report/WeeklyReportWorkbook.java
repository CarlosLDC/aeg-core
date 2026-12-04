package com.aeg.core.report;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import com.aeg.core.fiscalbook.AegManufacturerProfile;
import com.aeg.core.report.ReportRows.DistributorRow;
import com.aeg.core.report.ReportRows.EnajenacionRow;
import com.aeg.core.report.ReportRows.InventoryCounts;
import com.aeg.core.report.ReportSheets.Theme;
import com.aeg.core.report.VenezuelaStateRegions.RegionState;

public final class WeeklyReportWorkbook {

    static final String LEGAL_TEXT =
            "CANTIDAD DE MAQUINAS FISCALES ENAJENADAS O VENDIDAS DESDE SU PRIMERA AUTORIZACIÓN "
                    + "DE ACUERDO A LA PROVIDENCIA ADMINISTRATIVA Nº 0141 HASTA LA FECHA";

    private WeeklyReportWorkbook() {
    }

    public static byte[] write(
            LocalDate from,
            LocalDate to,
            List<EnajenacionRow> sales,
            InventoryCounts inventory,
            List<DistributorRow> distributors) {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Theme theme = ReportSheets.theme(workbook);
            ReportSheets.document(workbook, "Reporte semanal de enajenación");
            writeSalesMatrix(workbook, theme, from, to, sales);
            writeSaleDetail(workbook, theme, sales);
            writeInventory(workbook, theme, inventory);
            writePrices(workbook, theme, sales);
            writeDistributors(workbook, theme, distributors);
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException("No se pudo generar el reporte semanal.", ex);
        }
    }

    private static void writeSalesMatrix(
            XSSFWorkbook workbook,
            Theme theme,
            LocalDate from,
            LocalDate to,
            List<EnajenacionRow> sales) {
        XSSFSheet sheet = workbook.createSheet("VENTA MF");
        sheet.setColumnWidth(0, 10 * 256);
        sheet.setColumnWidth(1, 28 * 256);
        sheet.setColumnWidth(2, 22 * 256);
        sheet.setColumnWidth(3, 14 * 256);
        sheet.setColumnWidth(4, 18 * 256);
        String period = ReportWindows.formatDay(from) + " - " + ReportWindows.formatDay(to);
        ReportSheets.brand(sheet, theme, "Reporte semanal de enajenación", ReportSheets.companyLine(), 4);

        int top = ReportSheets.BANNER_ROWS;
        Row provider = sheet.createRow(top);
        provider.setHeightInPoints(20);
        ReportSheets.text(provider, 2, "NOMBRE DEL PROVEEDOR:", theme.label);
        ReportSheets.text(provider, 3, AegManufacturerProfile.BUSINESS_NAME, theme.value);

        Row heading = sheet.createRow(top + 3);
        heading.setHeightInPoints(22);
        ReportSheets.text(heading, 1, "REPORTE DE ENAJENACIÓN DE MAQUINAS FISCALES", theme.section);

        Row legal = sheet.createRow(top + 5);
        legal.setHeightInPoints(36);
        ReportSheets.text(legal, 1, LEGAL_TEXT, theme.wrap);
        sheet.addMergedRegion(new CellRangeAddress(top + 5, top + 5, 1, 4));

        Row week = sheet.createRow(top + 7);
        week.setHeightInPoints(20);
        ReportSheets.text(week, 1, "REPORTE SEMANAL:", theme.label);
        ReportSheets.text(week, 2, period, theme.value);

        int headerRow = top + 8;
        Row titles = sheet.createRow(headerRow);
        titles.setHeightInPoints(22);
        ReportSheets.text(titles, 0, "Nº", theme.header);
        ReportSheets.text(titles, 1, "REGIÓN", theme.header);
        ReportSheets.text(titles, 2, "ESTADO", theme.header);
        ReportSheets.text(titles, 3, "TOTAL", theme.header);
        ReportSheets.text(titles, 4, "TOTAL REGIONAL", theme.header);

        Map<String, Long> byState = new LinkedHashMap<>();
        Map<String, Long> unmatched = new LinkedHashMap<>();
        for (EnajenacionRow sale : sales) {
            RegionState region = VenezuelaStateRegions.match(sale.clientState());
            if (region == null) {
                unmatched.merge(VenezuelaStateRegions.unmatchedLabel(sale.clientState()), 1L, Long::sum);
            } else {
                byState.merge(region.key(), 1L, Long::sum);
            }
        }

        int rowIndex = headerRow + 1;
        Integer previousRegion = null;
        long grand = 0;
        for (RegionState region : VenezuelaStateRegions.ROWS) {
            long count = byState.getOrDefault(region.key(), 0L);
            grand += count;
            Row row = sheet.createRow(rowIndex);
            row.setHeightInPoints(18);
            CellStyle text = ReportSheets.zebraText(theme, rowIndex);
            CellStyle number = ReportSheets.zebraNumber(theme, rowIndex);
            boolean firstOfRegion = previousRegion == null || previousRegion != region.regionNumber();
            if (firstOfRegion) {
                ReportSheets.number(row, 0, region.regionNumber(), number);
                ReportSheets.text(row, 1, region.region(), text);
                long regional = VenezuelaStateRegions.ROWS.stream()
                        .filter(item -> item.regionNumber() == region.regionNumber())
                        .mapToLong(item -> byState.getOrDefault(item.key(), 0L))
                        .sum();
                ReportSheets.number(row, 4, regional, number);
            } else {
                ReportSheets.blank(row, 0, text);
                ReportSheets.blank(row, 1, text);
                ReportSheets.blank(row, 4, text);
            }
            ReportSheets.text(row, 2, region.stateLabel(), text);
            ReportSheets.number(row, 3, count, number);
            previousRegion = region.regionNumber();
            rowIndex++;
        }
        for (Map.Entry<String, Long> extra : unmatched.entrySet()) {
            Row row = sheet.createRow(rowIndex);
            row.setHeightInPoints(18);
            CellStyle text = ReportSheets.zebraText(theme, rowIndex);
            CellStyle number = ReportSheets.zebraNumber(theme, rowIndex);
            ReportSheets.blank(row, 0, text);
            ReportSheets.text(row, 1, "OTROS", text);
            ReportSheets.text(row, 2, extra.getKey(), text);
            ReportSheets.number(row, 3, extra.getValue(), number);
            ReportSheets.blank(row, 4, text);
            grand += extra.getValue();
            rowIndex++;
        }
        Row total = sheet.createRow(rowIndex);
        total.setHeightInPoints(20);
        ReportSheets.blank(total, 0, theme.totalLabel);
        ReportSheets.blank(total, 1, theme.totalLabel);
        ReportSheets.text(total, 2, "TOTAL", theme.totalLabel);
        ReportSheets.number(total, 3, grand, theme.totalNumber);
        ReportSheets.blank(total, 4, theme.totalLabel);
        ReportSheets.finishTable(sheet, headerRow, rowIndex - 1, 0, 4);
    }

    private static void writeSaleDetail(XSSFWorkbook workbook, Theme theme, List<EnajenacionRow> sales) {
        XSSFSheet sheet = workbook.createSheet("DETALLE DE VENTA");
        int[] widths = {16, 32, 22, 26, 36, 18};
        for (int i = 0; i < widths.length; i++) {
            sheet.setColumnWidth(i, widths[i] * 256);
        }
        ReportSheets.brand(sheet, theme, "Detalle de ventas de máquinas fiscales", ReportSheets.companyLine(), 5);
        int headerRow = ReportSheets.BANNER_ROWS;
        Row titles = sheet.createRow(headerRow);
        titles.setHeightInPoints(30);
        String[] columns = {
                "ESTADO",
                "DISTRIBUIDOR",
                "RIF DE DISTRIBUIDOR",
                "SERIAL DE MÁQUINA FISCAL",
                "RAZON SOCIAL CLIENTE",
                "RIF CLIENTE"
        };
        for (int i = 0; i < columns.length; i++) {
            ReportSheets.text(titles, i, columns[i], theme.header);
        }
        int rowIndex = headerRow + 1;
        for (EnajenacionRow sale : sales) {
            Row row = sheet.createRow(rowIndex);
            row.setHeightInPoints(18);
            CellStyle text = ReportSheets.zebraText(theme, rowIndex);
            ReportSheets.text(row, 0, VenezuelaStateRegions.displayState(sale.clientState()), text);
            ReportSheets.text(row, 1, distributorName(sale), text);
            ReportSheets.text(row, 2, distributorRif(sale), text);
            ReportSheets.text(row, 3, sale.fiscalSerial(), text);
            ReportSheets.text(row, 4, sale.clientName(), text);
            ReportSheets.text(row, 5, sale.clientRif(), text);
            rowIndex++;
        }
        ReportSheets.finishTable(sheet, headerRow, rowIndex - 1, 0, columns.length - 1);
    }

    private static void writeInventory(XSSFWorkbook workbook, Theme theme, InventoryCounts inventory) {
        XSSFSheet sheet = workbook.createSheet("INVENTARIO");
        sheet.setColumnWidth(0, 18 * 256);
        sheet.setColumnWidth(1, 62 * 256);
        sheet.setColumnWidth(2, 18 * 256);
        ReportSheets.brand(sheet, theme, "Inventario de equipos", ReportSheets.companyLine(), 2);
        writeInventoryBlock(sheet, theme, 4, "INVENTARIO DE EQUIPOS  ALMACEN PROVEEDOR", inventory.warehouse());
        writeInventoryBlock(sheet, theme, 10, "INVENTARIO DE EQUIPOS  EN TRANSITO O ADUANAS PROVEEDOR", inventory.customs());
        writeInventoryBlock(sheet, theme, 16, "INVENTARIO DE EQUIPOS  TOTAL DISTRIBUIDORES", inventory.atDistributors());
    }

    private static void writeInventoryBlock(XSSFSheet sheet, Theme theme, int titleRow, String title, long quantity) {
        Row heading = sheet.createRow(titleRow);
        heading.setHeightInPoints(22);
        ReportSheets.text(heading, 1, title, theme.header);
        ReportSheets.blank(heading, 2, theme.header);
        sheet.addMergedRegion(new CellRangeAddress(titleRow, titleRow, 1, 2));
        Row labels = sheet.createRow(titleRow + 1);
        labels.setHeightInPoints(20);
        ReportSheets.text(labels, 1, "DESCRIPCIÓN", theme.header);
        ReportSheets.text(labels, 2, "CANTIDAD", theme.header);
        Row values = sheet.createRow(titleRow + 2);
        values.setHeightInPoints(20);
        ReportSheets.text(values, 1, "MAQUINA FISCAL", theme.text);
        ReportSheets.number(values, 2, quantity, theme.number);
    }

    private static void writePrices(XSSFWorkbook workbook, Theme theme, List<EnajenacionRow> sales) {
        XSSFSheet sheet = workbook.createSheet("PRECIO DE VENTA");
        int[] widths = {8, 18, 14, 28, 20, 32, 18, 18};
        for (int i = 0; i < widths.length; i++) {
            sheet.setColumnWidth(i, widths[i] * 256);
        }
        ReportSheets.brand(sheet, theme, "Precio de venta", ReportSheets.companyLine(), widths.length - 1);
        int headerRow = ReportSheets.BANNER_ROWS;
        Row titles = sheet.createRow(headerRow);
        titles.setHeightInPoints(30);
        String[] columns = {
                "Nº",
                "Serial",
                "Modelo",
                "Distribuidor",
                "RIF distribuidor",
                "Cliente",
                "RIF cliente",
                "Precio de venta"
        };
        for (int i = 0; i < columns.length; i++) {
            ReportSheets.text(titles, i, columns[i], theme.header);
        }
        int rowIndex = headerRow + 1;
        int number = 1;
        for (EnajenacionRow sale : sales) {
            Row row = sheet.createRow(rowIndex);
            row.setHeightInPoints(18);
            CellStyle text = ReportSheets.zebraText(theme, rowIndex);
            ReportSheets.number(row, 0, number++, ReportSheets.zebraNumber(theme, rowIndex));
            ReportSheets.text(row, 1, sale.fiscalSerial(), text);
            ReportSheets.text(row, 2, sale.modelCode(), text);
            ReportSheets.text(row, 3, distributorName(sale), text);
            ReportSheets.text(row, 4, distributorRif(sale), text);
            ReportSheets.text(row, 5, sale.clientName(), text);
            ReportSheets.text(row, 6, sale.clientRif(), text);
            ReportSheets.money(row, 7, sale.salePrice(), ReportSheets.zebraMoney(theme, rowIndex));
            rowIndex++;
        }
        ReportSheets.finishTable(sheet, headerRow, rowIndex - 1, 0, columns.length - 1);
    }

    private static void writeDistributors(XSSFWorkbook workbook, Theme theme, List<DistributorRow> distributors) {
        XSSFSheet sheet = workbook.createSheet("LISTADO DE DISTRIBUIDORES");
        int[] widths = {36, 18, 22, 18, 40, 22};
        for (int i = 0; i < widths.length; i++) {
            sheet.setColumnWidth(i, widths[i] * 256);
        }
        ReportSheets.brand(sheet, theme, "Distribuidores autorizados", ReportSheets.companyLine(), widths.length - 1);
        int headerRow = ReportSheets.BANNER_ROWS;
        Row titles = sheet.createRow(headerRow);
        titles.setHeightInPoints(30);
        String[] columns = {"Nombre", "Rif", "Ciudad", "Estado", "Dirección", "Numero de Contacto"};
        for (int i = 0; i < columns.length; i++) {
            ReportSheets.text(titles, i, columns[i], theme.header);
        }
        int rowIndex = headerRow + 1;
        for (DistributorRow distributor : distributors) {
            Row row = sheet.createRow(rowIndex);
            row.setHeightInPoints(18);
            CellStyle text = ReportSheets.zebraText(theme, rowIndex);
            ReportSheets.text(row, 0, distributor.name(), text);
            ReportSheets.text(row, 1, distributor.rif(), text);
            ReportSheets.text(row, 2, distributor.city(), text);
            ReportSheets.text(row, 3, distributor.state(), text);
            ReportSheets.text(row, 4, distributor.address(), text);
            ReportSheets.text(row, 5, distributor.phone(), text);
            rowIndex++;
        }
        ReportSheets.finishTable(sheet, headerRow, rowIndex - 1, 0, columns.length - 1);
    }

    private static String distributorName(EnajenacionRow sale) {
        if (sale.distributorName() == null || sale.distributorName().isBlank()) {
            return sale.directSale() ? AegManufacturerProfile.BUSINESS_NAME : "";
        }
        return sale.distributorName();
    }

    private static String distributorRif(EnajenacionRow sale) {
        if (sale.distributorRif() == null || sale.distributorRif().isBlank()) {
            return sale.directSale() ? AegManufacturerProfile.RIF : "";
        }
        return sale.distributorRif();
    }
}
