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
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import com.aeg.core.fiscalbook.AegManufacturerProfile;
import com.aeg.core.report.ReportRows.DistributorRow;
import com.aeg.core.report.ReportRows.EnajenacionRow;
import com.aeg.core.report.ReportRows.InventoryCounts;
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
            CellStyle header = ReportSheets.headerStyle(workbook);
            writeSalesMatrix(workbook, header, from, to, sales);
            writeSaleDetail(workbook, header, sales);
            writeInventory(workbook, header, inventory);
            writePrices(workbook, header, sales);
            writeDistributors(workbook, header, distributors);
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException("No se pudo generar el reporte semanal.", ex);
        }
    }

    private static void writeSalesMatrix(
            XSSFWorkbook workbook,
            CellStyle header,
            LocalDate from,
            LocalDate to,
            List<EnajenacionRow> sales) {
        Sheet sheet = workbook.createSheet("VENTA MF");
        ReportSheets.text(sheet.createRow(0), 2, "NOMBRE DEL PROVEEDOR:");
        ReportSheets.text(sheet.getRow(0), 3, AegManufacturerProfile.BUSINESS_NAME);
        ReportSheets.text(sheet.createRow(3), 1, "REPORTE DE ENAJENACIÓN DE MAQUINAS FISCALES");
        ReportSheets.text(sheet.createRow(5), 1, LEGAL_TEXT);
        Row week = sheet.createRow(7);
        ReportSheets.text(week, 1, "REPORTE SEMANAL:");
        ReportSheets.text(week, 2, ReportWindows.formatDay(from) + " - " + ReportWindows.formatDay(to));

        Row titles = sheet.createRow(8);
        ReportSheets.text(titles, 1, "REGIÓN", header);
        ReportSheets.text(titles, 2, "ESTADO", header);
        ReportSheets.text(titles, 3, "TOTAL", header);
        ReportSheets.text(titles, 4, "TOTAL REGIONAL", header);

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

        int rowIndex = 9;
        Integer previousRegion = null;
        long grand = 0;
        for (RegionState region : VenezuelaStateRegions.ROWS) {
            long count = byState.getOrDefault(region.key(), 0L);
            grand += count;
            Row row = sheet.createRow(rowIndex++);
            boolean firstOfRegion = previousRegion == null || previousRegion != region.regionNumber();
            if (firstOfRegion) {
                ReportSheets.number(row, 0, region.regionNumber());
                ReportSheets.text(row, 1, region.region());
                long regional = VenezuelaStateRegions.ROWS.stream()
                        .filter(item -> item.regionNumber() == region.regionNumber())
                        .mapToLong(item -> byState.getOrDefault(item.key(), 0L))
                        .sum();
                ReportSheets.number(row, 4, regional);
            }
            ReportSheets.text(row, 2, region.stateLabel());
            ReportSheets.number(row, 3, count);
            previousRegion = region.regionNumber();
        }
        for (Map.Entry<String, Long> extra : unmatched.entrySet()) {
            Row row = sheet.createRow(rowIndex++);
            ReportSheets.text(row, 1, "OTROS");
            ReportSheets.text(row, 2, extra.getKey());
            ReportSheets.number(row, 3, extra.getValue());
            grand += extra.getValue();
        }
        Row total = sheet.createRow(rowIndex);
        ReportSheets.text(total, 2, "TOTAL", header);
        ReportSheets.number(total, 3, grand);
        sheet.setColumnWidth(1, 28 * 256);
        sheet.setColumnWidth(2, 22 * 256);
        sheet.setColumnWidth(3, 12 * 256);
        sheet.setColumnWidth(4, 18 * 256);
    }

    private static void writeSaleDetail(XSSFWorkbook workbook, CellStyle header, List<EnajenacionRow> sales) {
        Sheet sheet = workbook.createSheet("DETALLE DE VENTA");
        ReportSheets.text(sheet.createRow(1), 1, "DETALLE DE VENTAS DE MÁQUINAS FISCALES", header);
        Row titles = sheet.createRow(3);
        String[] columns = {
                "ESTADO",
                "DISTRIBUIDOR",
                "RIF DE DISTRIBUIDOR",
                "SERIAL DE MÁQUINA FISCAL",
                "RAZON SOCIAL CLIENTE",
                "RIF CLIENTE"
        };
        for (int i = 0; i < columns.length; i++) {
            ReportSheets.text(titles, i, columns[i], header);
            sheet.setColumnWidth(i, 28 * 256);
        }
        int rowIndex = 4;
        for (EnajenacionRow sale : sales) {
            Row row = sheet.createRow(rowIndex++);
            ReportSheets.text(row, 0, VenezuelaStateRegions.displayState(sale.clientState()));
            ReportSheets.text(row, 1, distributorName(sale));
            ReportSheets.text(row, 2, distributorRif(sale));
            ReportSheets.text(row, 3, sale.fiscalSerial());
            ReportSheets.text(row, 4, sale.clientName());
            ReportSheets.text(row, 5, sale.clientRif());
        }
    }

    private static void writeInventory(XSSFWorkbook workbook, CellStyle header, InventoryCounts inventory) {
        Sheet sheet = workbook.createSheet("INVENTARIO");
        Row provider = sheet.createRow(0);
        ReportSheets.text(provider, 1, "NOMBRE DEL PROVEEDOR:");
        ReportSheets.text(provider, 2, AegManufacturerProfile.BUSINESS_NAME);
        writeInventoryBlock(sheet, header, 4, "INVENTARIO DE EQUIPOS  ALMACEN PROVEEDOR", inventory.warehouse());
        writeInventoryBlock(sheet, header, 10, "INVENTARIO DE EQUIPOS  EN TRANSITO O ADUANAS PROVEEDOR", inventory.customs());
        writeInventoryBlock(sheet, header, 16, "INVENTARIO DE EQUIPOS  TOTAL DISTRIBUIDORES", inventory.atDistributors());
        sheet.setColumnWidth(1, 62 * 256);
        sheet.setColumnWidth(2, 36 * 256);
    }

    private static void writeInventoryBlock(Sheet sheet, CellStyle header, int titleRow, String title, long quantity) {
        ReportSheets.text(sheet.createRow(titleRow), 1, title, header);
        Row labels = sheet.createRow(titleRow + 1);
        ReportSheets.text(labels, 1, "DESCRIPCIÓN", header);
        ReportSheets.text(labels, 2, "CANTIDAD", header);
        Row values = sheet.createRow(titleRow + 2);
        ReportSheets.text(values, 1, "MAQUINA FISCAL");
        ReportSheets.number(values, 2, quantity);
    }

    private static void writePrices(XSSFWorkbook workbook, CellStyle header, List<EnajenacionRow> sales) {
        Sheet sheet = workbook.createSheet("PRECIO DE VENTA");
        CellStyle money = workbook.createCellStyle();
        money.setDataFormat(workbook.createDataFormat().getFormat("#,##0.00"));
        Row provider = sheet.createRow(0);
        ReportSheets.text(provider, 0, "NOMBRE DEL PROVEEDOR:");
        ReportSheets.text(provider, 1, AegManufacturerProfile.BUSINESS_NAME);
        Row titles = sheet.createRow(2);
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
            ReportSheets.text(titles, i, columns[i], header);
            sheet.setColumnWidth(i, 24 * 256);
        }
        int rowIndex = 3;
        int number = 1;
        for (EnajenacionRow sale : sales) {
            Row row = sheet.createRow(rowIndex++);
            ReportSheets.number(row, 0, number++);
            ReportSheets.text(row, 1, sale.fiscalSerial());
            ReportSheets.text(row, 2, sale.modelCode());
            ReportSheets.text(row, 3, distributorName(sale));
            ReportSheets.text(row, 4, distributorRif(sale));
            ReportSheets.text(row, 5, sale.clientName());
            ReportSheets.text(row, 6, sale.clientRif());
            ReportSheets.money(row, 7, sale.salePrice(), money);
        }
    }

    private static void writeDistributors(XSSFWorkbook workbook, CellStyle header, List<DistributorRow> distributors) {
        Sheet sheet = workbook.createSheet("LISTADO DE DISTRIBUIDORES");
        Row titles = sheet.createRow(2);
        String[] columns = {"Nombre", "Rif", "Ciudad", "Estado", "Dirección", "Numero de Contacto"};
        for (int i = 0; i < columns.length; i++) {
            ReportSheets.text(titles, i + 1, columns[i], header);
            sheet.setColumnWidth(i + 1, 28 * 256);
        }
        int rowIndex = 3;
        for (DistributorRow distributor : distributors) {
            Row row = sheet.createRow(rowIndex++);
            ReportSheets.text(row, 1, distributor.name());
            ReportSheets.text(row, 2, distributor.rif());
            ReportSheets.text(row, 3, distributor.city());
            ReportSheets.text(row, 4, distributor.state());
            ReportSheets.text(row, 5, distributor.address());
            ReportSheets.text(row, 6, distributor.phone());
        }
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
