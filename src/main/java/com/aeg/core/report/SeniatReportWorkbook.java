package com.aeg.core.report;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import com.aeg.core.fiscalbook.AegManufacturerProfile;
import com.aeg.core.report.ReportRows.DistributorRow;
import com.aeg.core.report.ReportRows.EnajenacionRow;
import com.aeg.core.report.ReportRows.InspectionRow;
import com.aeg.core.report.ReportRows.SoftwareRow;
import com.aeg.core.report.ReportRows.SparePartRow;
import com.aeg.core.report.ReportRows.TransmissionRow;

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
            CellStyle header = ReportSheets.headerStyle(workbook);
            writeEquipment(workbook, header, equipment);
            writeInspections(workbook, header, inspections);
            writeParts(workbook, header, parts);
            writeTransmission(workbook, header, transmission);
            writeDistributors(workbook, header, distributors);
            writeSoftware(workbook, header, software);
            writeSerialCriterion(workbook, header);
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException("No se pudo generar el reporte SENIAT.", ex);
        }
    }

    private static void writeEquipment(XSSFWorkbook workbook, CellStyle header, List<EnajenacionRow> equipment) {
        Sheet sheet = workbook.createSheet("1. EQUIPOS ENAJENADOS");
        headerRow(sheet, header,
                "Serial", "Modelo", "Fecha Instalación", "Nombre Fiscal Cliente", "RIF Cliente",
                "Dirección", "Estado", "Distribuidor", "Nro. Factura");
        int rowIndex = 1;
        for (EnajenacionRow row : equipment) {
            Row excel = sheet.createRow(rowIndex++);
            ReportSheets.text(excel, 0, row.fiscalSerial());
            ReportSheets.text(excel, 1, row.modelCode());
            ReportSheets.text(excel, 2, ReportWindows.formatIso(row.operationDate()));
            ReportSheets.text(excel, 3, row.clientName());
            ReportSheets.text(excel, 4, row.clientRif());
            ReportSheets.text(excel, 5, row.clientAddress());
            ReportSheets.text(excel, 6, VenezuelaStateRegions.displayState(row.clientState()));
            ReportSheets.text(excel, 7, distributorName(row));
            ReportSheets.text(excel, 8, row.invoiceNumber());
        }
    }

    private static void writeInspections(XSSFWorkbook workbook, CellStyle header, List<InspectionRow> inspections) {
        Sheet sheet = workbook.createSheet("2. INSPECCIONES");
        headerRow(sheet, header,
                "Nro. Serial", "Tipo (código)", "Tipo (descripción)", "Fecha", "Técnico", "Observaciones");
        int rowIndex = 1;
        for (InspectionRow row : inspections) {
            Row excel = sheet.createRow(rowIndex++);
            ReportSheets.text(excel, 0, row.serial());
            ReportSheets.text(excel, 1, row.typeCode());
            ReportSheets.text(excel, 2, row.typeDescription());
            ReportSheets.text(excel, 3, ReportWindows.formatIso(row.date()));
            ReportSheets.text(excel, 4, row.technician());
            ReportSheets.text(excel, 5, row.notes());
        }
    }

    private static void writeDistributors(XSSFWorkbook workbook, CellStyle header, List<DistributorRow> distributors) {
        Sheet sheet = workbook.createSheet("5. DISTRIBUIDORES");
        headerRow(sheet, header, "Nombre", "RIF", "Empresa", "Estado", "Ciudad", "Dirección", "Teléfono", "Rol");
        int rowIndex = 1;
        for (DistributorRow row : distributors) {
            Row excel = sheet.createRow(rowIndex++);
            ReportSheets.text(excel, 0, row.name());
            ReportSheets.text(excel, 1, row.rif());
            ReportSheets.text(excel, 2, row.name());
            ReportSheets.text(excel, 3, row.state());
            ReportSheets.text(excel, 4, row.city());
            ReportSheets.text(excel, 5, row.address());
            ReportSheets.text(excel, 6, row.phone());
            ReportSheets.text(excel, 7, "Distribuidor");
        }
    }

    private static void writeSoftware(XSSFWorkbook workbook, CellStyle header, List<SoftwareRow> software) {
        Sheet sheet = workbook.createSheet("6. PROVEEDORES SOFTWARE");
        headerRow(sheet, header,
                "Nombre Software", "Empresa Desarrolladora", "RIF", "Versión", "Fecha Integración",
                "S.O.", "Lenguaje", "Contacto", "Email", "Teléfono");
        int rowIndex = 1;
        for (SoftwareRow row : software) {
            Row excel = sheet.createRow(rowIndex++);
            ReportSheets.text(excel, 0, row.name());
            ReportSheets.text(excel, 1, row.developerName());
            ReportSheets.text(excel, 2, row.developerRif());
            ReportSheets.text(excel, 3, row.version());
            ReportSheets.text(excel, 4, ReportWindows.formatIso(row.integratedOn()));
            ReportSheets.text(excel, 5, row.operatingSystems());
            ReportSheets.text(excel, 6, row.languages());
            ReportSheets.text(excel, 7, row.contactName());
            ReportSheets.text(excel, 8, row.contactEmail());
            ReportSheets.text(excel, 9, row.contactPhone());
        }
    }

    private static void writeParts(XSSFWorkbook workbook, CellStyle header, List<SparePartRow> parts) {
        Sheet sheet = workbook.createSheet("3. PARTES Y REPUESTOS");
        headerRow(sheet, header, "Código", "Descripción", "Cantidad Disponible", "Unidad", "Observaciones");
        int rowIndex = 1;
        for (SparePartRow row : parts) {
            Row excel = sheet.createRow(rowIndex++);
            ReportSheets.text(excel, 0, row.code());
            ReportSheets.text(excel, 1, row.description());
            ReportSheets.number(excel, 2, row.quantity());
            ReportSheets.text(excel, 3, row.unit());
            ReportSheets.text(excel, 4, row.notes());
        }
    }

    private static void writeTransmission(XSSFWorkbook workbook, CellStyle header, List<TransmissionRow> transmission) {
        Sheet sheet = workbook.createSheet("4. ESTATUS TRANSMISION");
        headerRow(sheet, header,
                "Serial", "Modelo", "Último Z Emitido (Nro)", "Fecha Z Emitido",
                "Último Z Transmitido (Nro)", "Fecha Z Transmitido", "Respuesta SENIAT");
        int rowIndex = 1;
        for (TransmissionRow row : transmission) {
            Row excel = sheet.createRow(rowIndex++);
            ReportSheets.text(excel, 0, row.serial());
            ReportSheets.text(excel, 1, row.model());
            if (row.emittedNumber() == null) {
                ReportSheets.text(excel, 2, "");
            } else {
                ReportSheets.number(excel, 2, row.emittedNumber());
            }
            ReportSheets.text(excel, 3, ReportWindows.formatIso(row.emittedDate()));
            ReportSheets.text(excel, 4, "");
            ReportSheets.text(excel, 5, "");
            ReportSheets.text(excel, 6, "");
        }
    }

    private static void writeSerialCriterion(XSSFWorkbook workbook, CellStyle header) {
        Sheet sheet = workbook.createSheet("7. CRITERIO DE SERIALES");
        ReportSheets.text(sheet.createRow(0), 0, "CRITERIO DE ASIGNACIÓN DE SERIALES", header);
        CellStyle wrap = ReportSheets.wrapStyle(workbook);
        ReportSheets.text(sheet.createRow(2), 0, SERIAL_CRITERION, wrap);
        sheet.setColumnWidth(0, 120 * 256);
        sheet.getRow(2).setHeightInPoints(72);
    }

    private static void headerRow(Sheet sheet, CellStyle header, String... columns) {
        Row row = sheet.createRow(0);
        for (int i = 0; i < columns.length; i++) {
            ReportSheets.text(row, i, columns[i], header);
            sheet.setColumnWidth(i, 24 * 256);
        }
    }

    private static String distributorName(EnajenacionRow sale) {
        if (sale.distributorName() == null || sale.distributorName().isBlank()) {
            return sale.directSale() ? AegManufacturerProfile.BUSINESS_NAME : "";
        }
        return sale.distributorName();
    }
}
