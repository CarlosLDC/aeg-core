package com.aeg.core.report;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import com.aeg.core.fiscalbook.AegManufacturerProfile;
import com.aeg.core.report.ReportRows.DistributorRow;
import com.aeg.core.report.ReportRows.EnajenacionRow;
import com.aeg.core.report.ReportRows.InspectionRow;
import com.aeg.core.report.ReportRows.SoftwareRow;
import com.aeg.core.report.ReportRows.SparePartRow;
import com.aeg.core.report.ReportRows.TransmissionRow;
import com.aeg.core.report.ReportSheets.Theme;

public final class SeniatReportWorkbook {

    static final String SERIAL_CRITERION =
            "Los seriales asignados a los equipos fiscales enajenados por "
                    + AegManufacturerProfile.BUSINESS_NAME
                    + " se generan de forma única e irrepetible: tres letras del modelo seguidas de siete dígitos "
                    + "(por ejemplo GRA0000350). Una vez asignado un serial a un equipo, no se reutiliza bajo ninguna circunstancia.";

    private SeniatReportWorkbook() {
    }

    public static byte[] write(
            List<EnajenacionRow> equipment,
            List<InspectionRow> inspections,
            List<SparePartRow> parts,
            List<TransmissionRow> transmission,
            List<DistributorRow> distributors,
            List<SoftwareRow> software) {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Theme theme = ReportSheets.theme(workbook);
            ReportSheets.document(workbook, "Libro SENIAT");
            writeEquipment(workbook, theme, equipment);
            writeInspections(workbook, theme, inspections);
            writeParts(workbook, theme, parts);
            writeTransmission(workbook, theme, transmission);
            writeDistributors(workbook, theme, distributors);
            writeSoftware(workbook, theme, software);
            writeSerialCriterion(workbook, theme);
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException("No se pudo generar el reporte SENIAT.", ex);
        }
    }

    private static void writeEquipment(XSSFWorkbook workbook, Theme theme, List<EnajenacionRow> equipment) {
        XSSFSheet sheet = workbook.createSheet("1. EQUIPOS ENAJENADOS");
        int headerRow = prepare(sheet, theme, "Equipos enajenados",
                18, 14, 18, 36, 16, 42, 16, 28, 16);
        int rowIndex = headerRow + 1;
        String[] columns = {
                "Serial", "Modelo", "Fecha Instalación", "Nombre Fiscal Cliente", "RIF Cliente",
                "Dirección", "Estado", "Distribuidor", "Nro. Factura"
        };
        header(sheet, theme, headerRow, columns);
        for (EnajenacionRow row : equipment) {
            Row excel = bodyRow(sheet, rowIndex);
            CellStyle text = ReportSheets.zebraText(theme, rowIndex);
            ReportSheets.text(excel, 0, row.fiscalSerial(), text);
            ReportSheets.text(excel, 1, row.modelCode(), text);
            ReportSheets.text(excel, 2, ReportWindows.formatIso(row.operationDate()), text);
            ReportSheets.text(excel, 3, row.clientName(), text);
            ReportSheets.text(excel, 4, row.clientRif(), text);
            ReportSheets.text(excel, 5, row.clientAddress(), text);
            ReportSheets.text(excel, 6, VenezuelaStateRegions.displayState(row.clientState()), text);
            ReportSheets.text(excel, 7, distributorName(row), text);
            ReportSheets.text(excel, 8, row.invoiceNumber(), text);
            rowIndex++;
        }
        ReportSheets.finishTable(sheet, headerRow, rowIndex - 1, 0, columns.length - 1);
    }

    private static void writeInspections(XSSFWorkbook workbook, Theme theme, List<InspectionRow> inspections) {
        XSSFSheet sheet = workbook.createSheet("2. INSPECCIONES");
        int headerRow = prepare(sheet, theme, "Inspecciones", 18, 16, 32, 16, 24, 40);
        int rowIndex = headerRow + 1;
        String[] columns = {
                "Nro. Serial", "Tipo (código)", "Tipo (descripción)", "Fecha", "Técnico", "Observaciones"
        };
        header(sheet, theme, headerRow, columns);
        for (InspectionRow row : inspections) {
            Row excel = bodyRow(sheet, rowIndex);
            CellStyle text = ReportSheets.zebraText(theme, rowIndex);
            ReportSheets.text(excel, 0, row.serial(), text);
            ReportSheets.text(excel, 1, row.typeCode(), text);
            ReportSheets.text(excel, 2, row.typeDescription(), text);
            ReportSheets.text(excel, 3, ReportWindows.formatIso(row.date()), text);
            ReportSheets.text(excel, 4, row.technician(), text);
            ReportSheets.text(excel, 5, row.notes(), text);
            rowIndex++;
        }
        ReportSheets.finishTable(sheet, headerRow, rowIndex - 1, 0, columns.length - 1);
    }

    private static void writeParts(XSSFWorkbook workbook, Theme theme, List<SparePartRow> parts) {
        XSSFSheet sheet = workbook.createSheet("3. PARTES Y REPUESTOS");
        int headerRow = prepare(sheet, theme, "Partes y repuestos", 16, 42, 22, 14, 36);
        int rowIndex = headerRow + 1;
        String[] columns = {"Código", "Descripción", "Cantidad Disponible", "Unidad", "Observaciones"};
        header(sheet, theme, headerRow, columns);
        for (SparePartRow row : parts) {
            Row excel = bodyRow(sheet, rowIndex);
            CellStyle text = ReportSheets.zebraText(theme, rowIndex);
            ReportSheets.text(excel, 0, row.code(), text);
            ReportSheets.text(excel, 1, row.description(), text);
            ReportSheets.number(excel, 2, row.quantity(), ReportSheets.zebraNumber(theme, rowIndex));
            ReportSheets.text(excel, 3, row.unit(), text);
            ReportSheets.text(excel, 4, row.notes(), text);
            rowIndex++;
        }
        ReportSheets.finishTable(sheet, headerRow, rowIndex - 1, 0, columns.length - 1);
    }

    private static void writeTransmission(XSSFWorkbook workbook, Theme theme, List<TransmissionRow> transmission) {
        XSSFSheet sheet = workbook.createSheet("4. ESTATUS TRANSMISION");
        int headerRow = prepare(sheet, theme, "Estatus de transmisión", 18, 14, 24, 18, 26, 18, 28);
        int rowIndex = headerRow + 1;
        String[] columns = {
                "Serial", "Modelo", "Último Z Emitido (Nro)", "Fecha Z Emitido",
                "Último Z Transmitido (Nro)", "Fecha Z Transmitido", "Respuesta SENIAT"
        };
        header(sheet, theme, headerRow, columns);
        for (TransmissionRow row : transmission) {
            Row excel = bodyRow(sheet, rowIndex);
            CellStyle text = ReportSheets.zebraText(theme, rowIndex);
            ReportSheets.text(excel, 0, row.serial(), text);
            ReportSheets.text(excel, 1, row.model(), text);
            if (row.emittedNumber() == null) {
                ReportSheets.text(excel, 2, "", text);
            } else {
                ReportSheets.number(excel, 2, row.emittedNumber(), ReportSheets.zebraNumber(theme, rowIndex));
            }
            ReportSheets.text(excel, 3, ReportWindows.formatIso(row.emittedDate()), text);
            ReportSheets.text(excel, 4, "", text);
            ReportSheets.text(excel, 5, "", text);
            ReportSheets.text(excel, 6, "", text);
            rowIndex++;
        }
        ReportSheets.finishTable(sheet, headerRow, rowIndex - 1, 0, columns.length - 1);
    }

    private static void writeDistributors(XSSFWorkbook workbook, Theme theme, List<DistributorRow> distributors) {
        XSSFSheet sheet = workbook.createSheet("5. DISTRIBUIDORES");
        int headerRow = prepare(sheet, theme, "Distribuidores", 32, 16, 32, 16, 18, 40, 18, 16);
        int rowIndex = headerRow + 1;
        String[] columns = {"Nombre", "RIF", "Empresa", "Estado", "Ciudad", "Dirección", "Teléfono", "Rol"};
        header(sheet, theme, headerRow, columns);
        for (DistributorRow row : distributors) {
            Row excel = bodyRow(sheet, rowIndex);
            CellStyle text = ReportSheets.zebraText(theme, rowIndex);
            ReportSheets.text(excel, 0, row.name(), text);
            ReportSheets.text(excel, 1, row.rif(), text);
            ReportSheets.text(excel, 2, row.name(), text);
            ReportSheets.text(excel, 3, row.state(), text);
            ReportSheets.text(excel, 4, row.city(), text);
            ReportSheets.text(excel, 5, row.address(), text);
            ReportSheets.text(excel, 6, row.phone(), text);
            ReportSheets.text(excel, 7, "Distribuidor", text);
            rowIndex++;
        }
        ReportSheets.finishTable(sheet, headerRow, rowIndex - 1, 0, columns.length - 1);
    }

    private static void writeSoftware(XSSFWorkbook workbook, Theme theme, List<SoftwareRow> software) {
        XSSFSheet sheet = workbook.createSheet("6. PROVEEDORES SOFTWARE");
        int headerRow = prepare(sheet, theme, "Proveedores de software",
                24, 28, 16, 14, 18, 18, 16, 22, 28, 16);
        int rowIndex = headerRow + 1;
        String[] columns = {
                "Nombre Software", "Empresa Desarrolladora", "RIF", "Versión", "Fecha Integración",
                "S.O.", "Lenguaje", "Contacto", "Email", "Teléfono"
        };
        header(sheet, theme, headerRow, columns);
        for (SoftwareRow row : software) {
            Row excel = bodyRow(sheet, rowIndex);
            CellStyle text = ReportSheets.zebraText(theme, rowIndex);
            ReportSheets.text(excel, 0, row.name(), text);
            ReportSheets.text(excel, 1, row.developerName(), text);
            ReportSheets.text(excel, 2, row.developerRif(), text);
            ReportSheets.text(excel, 3, row.version(), text);
            ReportSheets.text(excel, 4, ReportWindows.formatIso(row.integratedOn()), text);
            ReportSheets.text(excel, 5, row.operatingSystems(), text);
            ReportSheets.text(excel, 6, row.languages(), text);
            ReportSheets.text(excel, 7, row.contactName(), text);
            ReportSheets.text(excel, 8, row.contactEmail(), text);
            ReportSheets.text(excel, 9, row.contactPhone(), text);
            rowIndex++;
        }
        ReportSheets.finishTable(sheet, headerRow, rowIndex - 1, 0, columns.length - 1);
    }

    private static void writeSerialCriterion(XSSFWorkbook workbook, Theme theme) {
        XSSFSheet sheet = workbook.createSheet("7. CRITERIO DE SERIALES");
        for (int column = 0; column <= 6; column++) {
            sheet.setColumnWidth(column, 18 * 256);
        }
        ReportSheets.brand(sheet, theme, "Criterio de asignación de seriales", ReportSheets.companyLine(), 6);
        Row title = sheet.createRow(ReportSheets.BANNER_ROWS);
        title.setHeightInPoints(22);
        ReportSheets.text(title, 0, "CRITERIO DE ASIGNACIÓN DE SERIALES", theme.section);
        sheet.addMergedRegion(new CellRangeAddress(ReportSheets.BANNER_ROWS, ReportSheets.BANNER_ROWS, 0, 6));
        Row body = sheet.createRow(ReportSheets.BANNER_ROWS + 2);
        body.setHeightInPoints(72);
        ReportSheets.text(body, 0, SERIAL_CRITERION, theme.wrap);
        sheet.addMergedRegion(new CellRangeAddress(ReportSheets.BANNER_ROWS + 2, ReportSheets.BANNER_ROWS + 2, 0, 6));
    }

    private static int prepare(XSSFSheet sheet, Theme theme, String title, int... widths) {
        for (int i = 0; i < widths.length; i++) {
            sheet.setColumnWidth(i, widths[i] * 256);
        }
        ReportSheets.brand(sheet, theme, title, ReportSheets.companyLine(), widths.length - 1);
        return ReportSheets.BANNER_ROWS;
    }

    private static void header(XSSFSheet sheet, Theme theme, int headerRow, String... columns) {
        Row row = sheet.createRow(headerRow);
        row.setHeightInPoints(30);
        for (int i = 0; i < columns.length; i++) {
            ReportSheets.text(row, i, columns[i], theme.header);
        }
    }

    private static Row bodyRow(XSSFSheet sheet, int rowIndex) {
        Row row = sheet.createRow(rowIndex);
        row.setHeightInPoints(18);
        return row;
    }

    private static String distributorName(EnajenacionRow sale) {
        if (sale.distributorName() == null || sale.distributorName().isBlank()) {
            return sale.directSale() ? AegManufacturerProfile.BUSINESS_NAME : "";
        }
        return sale.distributorName();
    }
}
