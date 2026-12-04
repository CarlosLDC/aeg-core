package com.aeg.core.report;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.ClientAnchor;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Footer;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.PageMargin;
import org.apache.poi.ss.usermodel.PrintSetup;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.util.Units;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import com.aeg.core.fiscalbook.AegManufacturerProfile;

final class ReportSheets {

    /** Filas 0-2: logo, título y línea de marca. El contenido empieza en esta fila. */
    static final int BANNER_ROWS = 3;

    private static final int LOGO_HEIGHT_PX = 52;
    private static final int LOGO_WIDTH_PX = Math.round(LOGO_HEIGHT_PX * (650f / 304f));
    private static final int LOGO_PAD_X_PX = 8;
    private static final int LOGO_PAD_Y_PX = 6;
    private static final byte[] LOGO = loadLogo();

    private static final XSSFColor BLUE = color(0x00, 0x33, 0xFF);
    private static final XSSFColor BLUE_DARK = color(0x00, 0x29, 0xCC);
    private static final XSSFColor INK = color(0x0F, 0x17, 0x2A);
    private static final XSSFColor MUTED = color(0x64, 0x74, 0x8B);
    private static final XSSFColor WHITE = color(0xFF, 0xFF, 0xFF);
    private static final XSSFColor ZEBRA = color(0xF4, 0xF7, 0xFF);
    private static final XSSFColor TOTAL = color(0xE7, 0xED, 0xFF);
    private static final XSSFColor LINE = color(0xE2, 0xE8, 0xF0);

    private ReportSheets() {
    }

    static final class Theme {
        final int logoIndex;
        final CellStyle title;
        final CellStyle subtitle;
        final CellStyle section;
        final CellStyle label;
        final CellStyle value;
        final CellStyle header;
        final CellStyle text;
        final CellStyle textAlt;
        final CellStyle number;
        final CellStyle numberAlt;
        final CellStyle money;
        final CellStyle moneyAlt;
        final CellStyle totalLabel;
        final CellStyle totalNumber;
        final CellStyle wrap;
        final CellStyle accent;

        private Theme(
                int logoIndex,
                CellStyle title,
                CellStyle subtitle,
                CellStyle section,
                CellStyle label,
                CellStyle value,
                CellStyle header,
                CellStyle text,
                CellStyle textAlt,
                CellStyle number,
                CellStyle numberAlt,
                CellStyle money,
                CellStyle moneyAlt,
                CellStyle totalLabel,
                CellStyle totalNumber,
                CellStyle wrap,
                CellStyle accent) {
            this.logoIndex = logoIndex;
            this.title = title;
            this.subtitle = subtitle;
            this.section = section;
            this.label = label;
            this.value = value;
            this.header = header;
            this.text = text;
            this.textAlt = textAlt;
            this.number = number;
            this.numberAlt = numberAlt;
            this.money = money;
            this.moneyAlt = moneyAlt;
            this.totalLabel = totalLabel;
            this.totalNumber = totalNumber;
            this.wrap = wrap;
            this.accent = accent;
        }
    }

    static Theme theme(XSSFWorkbook workbook) {
        int logoIndex = workbook.addPicture(LOGO, Workbook.PICTURE_TYPE_PNG);
        XSSFFont titleFont = font(workbook, 16, true, INK);
        XSSFFont subtitleFont = font(workbook, 10, false, MUTED);
        XSSFFont sectionFont = font(workbook, 12, true, BLUE);
        XSSFFont labelFont = font(workbook, 10, false, MUTED);
        XSSFFont valueFont = font(workbook, 11, true, INK);
        XSSFFont headerFont = font(workbook, 10, true, WHITE);
        XSSFFont bodyFont = font(workbook, 10, false, INK);
        XSSFFont bodyAltFont = font(workbook, 10, false, INK);
        XSSFFont totalFont = font(workbook, 10, true, INK);
        XSSFFont wrapFont = font(workbook, 10, false, INK);

        CellStyle title = plain(workbook, titleFont, HorizontalAlignment.LEFT, false);
        CellStyle subtitle = plain(workbook, subtitleFont, HorizontalAlignment.LEFT, false);
        CellStyle section = plain(workbook, sectionFont, HorizontalAlignment.LEFT, false);
        CellStyle label = plain(workbook, labelFont, HorizontalAlignment.LEFT, false);
        CellStyle value = plain(workbook, valueFont, HorizontalAlignment.LEFT, false);
        CellStyle header = boxed(workbook, headerFont, BLUE, BLUE_DARK, HorizontalAlignment.CENTER, true);
        CellStyle text = boxed(workbook, bodyFont, WHITE, LINE, HorizontalAlignment.LEFT, false);
        CellStyle textAlt = boxed(workbook, bodyAltFont, ZEBRA, LINE, HorizontalAlignment.LEFT, false);
        CellStyle number = boxed(workbook, bodyFont, WHITE, LINE, HorizontalAlignment.RIGHT, false);
        CellStyle numberAlt = boxed(workbook, bodyAltFont, ZEBRA, LINE, HorizontalAlignment.RIGHT, false);
        CellStyle money = boxed(workbook, bodyFont, WHITE, LINE, HorizontalAlignment.RIGHT, false);
        CellStyle moneyAlt = boxed(workbook, bodyAltFont, ZEBRA, LINE, HorizontalAlignment.RIGHT, false);
        CellStyle totalLabel = boxed(workbook, totalFont, TOTAL, LINE, HorizontalAlignment.LEFT, false);
        CellStyle totalNumber = boxed(workbook, totalFont, TOTAL, LINE, HorizontalAlignment.RIGHT, false);
        CellStyle wrap = plain(workbook, wrapFont, HorizontalAlignment.LEFT, true);
        ((XSSFCellStyle) wrap).setVerticalAlignment(VerticalAlignment.TOP);
        CellStyle accent = plain(workbook, bodyFont, HorizontalAlignment.LEFT, false);
        XSSFCellStyle accentStyle = (XSSFCellStyle) accent;
        accentStyle.setFillForegroundColor(BLUE);
        accentStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

        short integer = workbook.createDataFormat().getFormat("#,##0");
        short decimal = workbook.createDataFormat().getFormat("#,##0.00");
        number.setDataFormat(integer);
        numberAlt.setDataFormat(integer);
        totalNumber.setDataFormat(integer);
        money.setDataFormat(decimal);
        moneyAlt.setDataFormat(decimal);

        return new Theme(
                logoIndex, title, subtitle, section, label, value, header,
                text, textAlt, number, numberAlt, money, moneyAlt,
                totalLabel, totalNumber, wrap, accent);
    }

    static void document(XSSFWorkbook workbook, String title) {
        var core = workbook.getProperties().getCoreProperties();
        core.setCreator(AegManufacturerProfile.BUSINESS_NAME);
        core.setTitle(title);
        core.setDescription("Reporte SENIAT");
    }

    static String companyLine() {
        return AegManufacturerProfile.BUSINESS_NAME + "  ·  RIF " + AegManufacturerProfile.RIF;
    }

    /**
     * Letterhead con el logo a la izquierda. El título empieza a la derecha del logo.
     * Hay que fijar el ancho de las columnas antes de llamar este método.
     */
    static void brand(XSSFSheet sheet, Theme theme, String title, String subtitle, int lastCol) {
        sheet.setDisplayGridlines(false);
        sheet.setPrintGridlines(false);
        sheet.setTabColor(BLUE);

        int end = Math.max(lastCol, 1);
        int titleCol = titleColumn(sheet, end);

        Row titleRow = sheet.createRow(0);
        titleRow.setHeightInPoints(34);
        text(titleRow, titleCol, title, theme.title);
        Row subtitleRow = sheet.createRow(1);
        subtitleRow.setHeightInPoints(20);
        text(subtitleRow, titleCol, subtitle, theme.subtitle);
        if (end > titleCol) {
            sheet.addMergedRegion(new CellRangeAddress(0, 0, titleCol, end));
            sheet.addMergedRegion(new CellRangeAddress(1, 1, titleCol, end));
        }

        Row rule = sheet.createRow(2);
        rule.setHeightInPoints(5);
        for (int column = 0; column <= end; column++) {
            text(rule, column, "", theme.accent);
        }
        placeLogo(sheet, theme.logoIndex);

        Footer footer = sheet.getFooter();
        footer.setLeft(AegManufacturerProfile.BUSINESS_NAME);
        footer.setRight("Página &P de &N");

        sheet.setFitToPage(true);
        sheet.setHorizontallyCenter(true);
        sheet.createFreezePane(0, BANNER_ROWS);
        PrintSetup print = sheet.getPrintSetup();
        print.setLandscape(true);
        print.setPaperSize(PrintSetup.A4_PAPERSIZE);
        print.setFitWidth((short) 1);
        print.setFitHeight((short) 0);
        sheet.setMargin(PageMargin.LEFT, 0.5);
        sheet.setMargin(PageMargin.RIGHT, 0.5);
        sheet.setMargin(PageMargin.TOP, 0.55);
        sheet.setMargin(PageMargin.BOTTOM, 0.55);
        sheet.setRepeatingRows(new CellRangeAddress(0, BANNER_ROWS - 1, 0, end));
    }

    static void finishTable(Sheet sheet, int headerRow, int lastRow, int firstCol, int lastCol) {
        if (headerRow <= BANNER_ROWS + 1) {
            sheet.createFreezePane(0, headerRow + 1);
        }
        sheet.setRepeatingRows(new CellRangeAddress(0, headerRow, firstCol, lastCol));
        sheet.setAutoFilter(new CellRangeAddress(headerRow, Math.max(headerRow, lastRow), firstCol, lastCol));
    }

    static CellStyle zebraText(Theme theme, int rowIndex) {
        return (rowIndex & 1) == 0 ? theme.textAlt : theme.text;
    }

    static CellStyle zebraNumber(Theme theme, int rowIndex) {
        return (rowIndex & 1) == 0 ? theme.numberAlt : theme.number;
    }

    static CellStyle zebraMoney(Theme theme, int rowIndex) {
        return (rowIndex & 1) == 0 ? theme.moneyAlt : theme.money;
    }

    static void text(Row row, int column, String value) {
        text(row, column, value, null);
    }

    static void text(Row row, int column, String value, CellStyle style) {
        Cell cell = row.createCell(column);
        cell.setCellValue(value == null ? "" : value);
        if (style != null) {
            cell.setCellStyle(style);
        }
    }

    static void blank(Row row, int column, CellStyle style) {
        text(row, column, "", style);
    }

    static void number(Row row, int column, long value) {
        number(row, column, value, null);
    }

    static void number(Row row, int column, long value, CellStyle style) {
        Cell cell = row.createCell(column);
        cell.setCellValue(value);
        if (style != null) {
            cell.setCellStyle(style);
        }
    }

    static void money(Row row, int column, BigDecimal value, CellStyle style) {
        Cell cell = row.createCell(column);
        if (value != null) {
            cell.setCellValue(value.doubleValue());
        }
        if (style != null) {
            cell.setCellStyle(style);
        }
    }

    static String blank(String value) {
        return value == null ? "" : value.trim();
    }

    private static int titleColumn(XSSFSheet sheet, int lastCol) {
        float needed = LOGO_PAD_X_PX + LOGO_WIDTH_PX + 10f;
        float covered = 0;
        int column = 0;
        while (column < lastCol && covered < needed) {
            covered += sheet.getColumnWidthInPixels(column);
            column++;
        }
        return Math.min(Math.max(column, 1), lastCol);
    }

    private static void placeLogo(XSSFSheet sheet, int pictureIdx) {
        XSSFDrawing drawing = sheet.createDrawingPatriarch();
        XSSFClientAnchor anchor = new XSSFClientAnchor();
        anchor.setCol1(0);
        anchor.setRow1(0);
        anchor.setDx1(Units.pixelToEMU(LOGO_PAD_X_PX));
        anchor.setDy1(Units.pixelToEMU(LOGO_PAD_Y_PX));
        placeEnd(anchor, sheet, LOGO_PAD_X_PX + LOGO_WIDTH_PX, LOGO_PAD_Y_PX + LOGO_HEIGHT_PX);
        anchor.setAnchorType(ClientAnchor.AnchorType.MOVE_DONT_RESIZE);
        drawing.createPicture(anchor, pictureIdx);
    }

    /** Fija el extremo del ancla para que el logo mida lo pedido, sin salir del borde de una celda. */
    private static void placeEnd(XSSFClientAnchor anchor, XSSFSheet sheet, int endXPx, int endYPx) {
        int cursorX = Units.pixelToEMU(endXPx);
        int column = 0;
        while (column < 12) {
            int columnEmu = Math.max(
                    Units.EMU_PER_PIXEL,
                    Units.pixelToEMU(Math.max(1, Math.round(sheet.getColumnWidthInPixels(column)))));
            if (cursorX <= columnEmu) {
                anchor.setCol2(column);
                anchor.setDx2(cursorX);
                break;
            }
            cursorX -= columnEmu;
            column++;
        }
        int cursorY = Units.pixelToEMU(endYPx);
        int rowIndex = 0;
        while (rowIndex < 6) {
            Row row = sheet.getRow(rowIndex);
            float points = row == null ? sheet.getDefaultRowHeightInPoints() : row.getHeightInPoints();
            int rowEmu = Math.max(Units.EMU_PER_PIXEL, Math.round(points * Units.EMU_PER_POINT));
            if (cursorY <= rowEmu) {
                anchor.setRow2(rowIndex);
                anchor.setDy2(cursorY);
                return;
            }
            cursorY -= rowEmu;
            rowIndex++;
        }
    }

    private static CellStyle plain(XSSFWorkbook workbook, XSSFFont font, HorizontalAlignment align, boolean wrap) {
        XSSFCellStyle style = workbook.createCellStyle();
        style.setFont(font);
        style.setAlignment(align);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setWrapText(wrap);
        return style;
    }

    private static CellStyle boxed(
            XSSFWorkbook workbook,
            XSSFFont font,
            XSSFColor fill,
            XSSFColor border,
            HorizontalAlignment align,
            boolean wrap) {
        XSSFCellStyle style = (XSSFCellStyle) plain(workbook, font, align, wrap);
        style.setFillForegroundColor(fill);
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        style.setTopBorderColor(border);
        style.setBottomBorderColor(border);
        style.setLeftBorderColor(border);
        style.setRightBorderColor(border);
        return style;
    }

    private static XSSFFont font(XSSFWorkbook workbook, int size, boolean bold, XSSFColor color) {
        XSSFFont font = workbook.createFont();
        font.setFontName("Calibri");
        font.setFontHeightInPoints((short) size);
        font.setBold(bold);
        font.setColor(color);
        return font;
    }

    private static XSSFColor color(int red, int green, int blue) {
        return new XSSFColor(new byte[] {(byte) red, (byte) green, (byte) blue}, null);
    }

    private static byte[] loadLogo() {
        try (InputStream in = ReportSheets.class.getResourceAsStream("/branding/aeg-logo.png")) {
            if (in == null) {
                throw new IllegalStateException("No está el logo de AEG para los reportes.");
            }
            return in.readAllBytes();
        } catch (IOException ex) {
            throw new UncheckedIOException("No se pudo leer el logo de AEG.", ex);
        }
    }
}
