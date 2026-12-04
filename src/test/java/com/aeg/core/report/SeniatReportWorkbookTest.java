package com.aeg.core.report;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import com.aeg.core.report.ReportRows.DistributorRow;
import com.aeg.core.report.ReportRows.EnajenacionRow;
import com.aeg.core.report.ReportRows.InspectionRow;
import com.aeg.core.report.ReportRows.InventoryCounts;
import com.aeg.core.report.ReportRows.SoftwareRow;
import com.aeg.core.report.ReportRows.SparePartRow;
import com.aeg.core.report.ReportRows.TransmissionRow;

class SeniatReportWorkbookTest {

    @Test
    void weeklyCountsStatesInventoryAndPrices() throws Exception {
        List<EnajenacionRow> sales = List.of(
                EnajenacionRow.sale("GRA0000002", LocalDate.of(2026, 11, 28), "Miranda",
                        "KINPE", "J-502995781", false, new BigDecimal("150.50"), "Cliente A", "J-111"),
                EnajenacionRow.sale("GRA0000001", LocalDate.of(2026, 11, 27), "miranda",
                        "KINPE", "J-502995781", false, new BigDecimal("10"), "Cliente B", "J-222"),
                EnajenacionRow.sale("GRA0000003", LocalDate.of(2026, 11, 30), "Carabobo",
                        "STC", "J-506425297", false, null, "Cliente C", "J-333"),
                EnajenacionRow.sale("GRA0000004", LocalDate.of(2026, 12, 1), "Texas",
                        "", "", true, new BigDecimal("1"), "Cliente D", "J-444"));
        byte[] bytes = WeeklyReportWorkbook.write(
                LocalDate.of(2026, 11, 27),
                LocalDate.of(2026, 12, 4),
                sales,
                new InventoryCounts(22, 36, 300),
                List.of(new DistributorRow(
                        "KINPE TECNOLOGIA,C.A", "J-502995781", "Guayana", "Bolívar", "Av Americas", "0414")));

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet matrix = workbook.getSheet("VENTA MF");
            Row miranda = findByColumn(matrix, 2, "MIRANDA");
            Row aragua = findByColumn(matrix, 2, "ARAGUA");
            Row carabobo = findByColumn(matrix, 2, "CARABOBO");
            Row texas = findByColumn(matrix, 2, "TEXAS");
            Row total = findByColumn(matrix, 2, "TOTAL");
            assertThat(miranda.getCell(3).getNumericCellValue()).isEqualTo(2);
            assertThat(miranda.getCell(4).getNumericCellValue()).isEqualTo(2);
            assertThat(aragua.getCell(4).getNumericCellValue()).isEqualTo(1);
            assertThat(carabobo.getCell(3).getNumericCellValue()).isEqualTo(1);
            assertThat(texas.getCell(1).getStringCellValue()).isEqualTo("OTROS");
            assertThat(total.getCell(3).getNumericCellValue()).isEqualTo(4);
            assertThat(matrix.getRow(10).getCell(2).getStringCellValue()).isEqualTo("27/11/2026 - 04/12/2026");
            assertThat(matrix.getRow(0).getCell(2).getStringCellValue()).contains("enajenación");

            Sheet detail = workbook.getSheet("DETALLE DE VENTA");
            assertThat(detail.getRow(4).getCell(3).getStringCellValue()).isEqualTo("GRA0000002");

            Sheet inventory = workbook.getSheet("INVENTARIO");
            assertThat(inventory.getRow(6).getCell(2).getNumericCellValue()).isEqualTo(22);
            assertThat(inventory.getRow(12).getCell(2).getNumericCellValue()).isEqualTo(300);
            assertThat(inventory.getRow(18).getCell(2).getNumericCellValue()).isEqualTo(36);

            Sheet prices = workbook.getSheet("PRECIO DE VENTA");
            assertThat(prices.getRow(4).getCell(1).getStringCellValue()).isEqualTo("GRA0000002");
            assertThat(prices.getRow(4).getCell(7).getNumericCellValue()).isEqualTo(150.50);

            Sheet distributors = workbook.getSheet("LISTADO DE DISTRIBUIDORES");
            assertThat(distributors.getRow(4).getCell(0).getStringCellValue()).isEqualTo("KINPE TECNOLOGIA,C.A");
            assertBranded(workbook);
        }
    }

    @Test
    void seniatWorkbookFillsPartsTransmissionAndSoftwareContact() throws Exception {
        EnajenacionRow equipment = new EnajenacionRow(
                "GRA0000350", "HKA80", LocalDate.of(2026, 1, 30),
                "Cliente", "J-500602626", "Av 1", "Miranda",
                "KINPE", "J-502995781", false, BigDecimal.TEN, "F-100");
        byte[] bytes = SeniatReportWorkbook.write(
                List.of(equipment),
                List.of(
                        new InspectionRow("GRA0000350", "01", "Inspección anual",
                                LocalDate.of(2026, 3, 1), "Ana", "Ok"),
                        new InspectionRow("GRA0000350", "02", "Servicio técnico",
                                LocalDate.of(2026, 4, 2), "Luis", "")),
                List.of(new SparePartRow("CAB-01", "Cable de poder", 4, "UND", "Stock")),
                List.of(new TransmissionRow("GRA0000350", "HKA80", 128, LocalDate.of(2026, 4, 2))),
                List.of(new DistributorRow("KINPE", "J-502995781", "Guayana", "Bolívar", "Av", "0414")),
                List.of(new SoftwareRow(
                        "A2", "SRJ", "J-502992436", "1.97.24", LocalDate.of(2025, 6, 17),
                        "Windows", "C#", "Ana Pérez", "ana@srj.com", "0414-000")));

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet equipos = workbook.getSheet("1. EQUIPOS ENAJENADOS");
            assertThat(equipos.getRow(4).getCell(0).getStringCellValue()).isEqualTo("GRA0000350");
            assertThat(equipos.getRow(4).getCell(2).getStringCellValue()).isEqualTo("2026-01-30");
            assertThat(equipos.getRow(4).getCell(6).getStringCellValue()).isEqualTo("MIRANDA");
            assertThat(equipos.getRow(4).getCell(8).getStringCellValue()).isEqualTo("F-100");

            Sheet inspections = workbook.getSheet("2. INSPECCIONES");
            assertThat(inspections.getRow(4).getCell(1).getStringCellValue()).isEqualTo("01");
            assertThat(inspections.getRow(5).getCell(1).getStringCellValue()).isEqualTo("02");

            Sheet parts = workbook.getSheet("3. PARTES Y REPUESTOS");
            assertThat(parts.getRow(4).getCell(0).getStringCellValue()).isEqualTo("CAB-01");
            assertThat(parts.getRow(4).getCell(1).getStringCellValue()).isEqualTo("Cable de poder");
            assertThat(parts.getRow(4).getCell(2).getNumericCellValue()).isEqualTo(4);

            Sheet transmission = workbook.getSheet("4. ESTATUS TRANSMISION");
            assertThat(transmission.getRow(4).getCell(0).getStringCellValue()).isEqualTo("GRA0000350");
            assertThat(transmission.getRow(4).getCell(2).getNumericCellValue()).isEqualTo(128);
            assertThat(transmission.getRow(4).getCell(3).getStringCellValue()).isEqualTo("2026-04-02");
            assertThat(transmission.getRow(4).getCell(4).getStringCellValue()).isEmpty();
            assertThat(transmission.getRow(4).getCell(5).getStringCellValue()).isEmpty();
            assertThat(transmission.getRow(4).getCell(6).getStringCellValue()).isEmpty();

            Sheet distributors = workbook.getSheet("5. DISTRIBUIDORES");
            assertThat(distributors.getRow(4).getCell(7).getStringCellValue()).isEqualTo("Distribuidor");

            Sheet software = workbook.getSheet("6. PROVEEDORES SOFTWARE");
            assertThat(software.getRow(4).getCell(0).getStringCellValue()).isEqualTo("A2");
            assertThat(software.getRow(4).getCell(7).getStringCellValue()).isEqualTo("Ana Pérez");
            assertThat(software.getRow(4).getCell(8).getStringCellValue()).isEqualTo("ana@srj.com");
            assertThat(software.getRow(4).getCell(9).getStringCellValue()).isEqualTo("0414-000");

            String criterion = workbook.getSheet("7. CRITERIO DE SERIALES").getRow(5).getCell(0).getStringCellValue();
            assertThat(criterion).contains("GRA0000350");
            assertThat(criterion).doesNotContain("AEG000001");
            assertBranded(workbook);
        }
    }

    private static void assertBranded(XSSFWorkbook workbook) {
        assertThat(workbook.getAllPictures()).isNotEmpty();
        for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
            XSSFSheet sheet = workbook.getSheetAt(i);
            assertThat(sheet.getDrawingPatriarch()).isNotNull();
            assertThat(sheet.getDrawingPatriarch().getShapes()).isNotEmpty();
        }
    }

    private static Row findByColumn(Sheet sheet, int column, String value) {
        for (Row row : sheet) {
            Cell cell = row.getCell(column);
            if (cell != null && cell.getCellType() == CellType.STRING && value.equals(cell.getStringCellValue())) {
                return row;
            }
        }
        throw new AssertionError("No está " + value);
    }
}
