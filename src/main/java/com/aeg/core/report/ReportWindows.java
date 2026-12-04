package com.aeg.core.report;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class ReportWindows {

    public static final ZoneId ZONE = ZoneId.of("America/Caracas");
    public static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter ISO_DAY = DateTimeFormatter.ISO_LOCAL_DATE;

    private ReportWindows() {
    }

    public static LocalDate operationDate(OffsetDateTime installation, OffsetDateTime authorizedAt) {
        OffsetDateTime source = installation != null ? installation : authorizedAt;
        if (source == null) {
            return null;
        }
        return source.atZoneSameInstant(ZONE).toLocalDate();
    }

    public static boolean inInclusiveRange(LocalDate date, LocalDate from, LocalDate to) {
        return date != null && !date.isBefore(from) && !date.isAfter(to);
    }

    public static boolean inMonth(LocalDate date, YearMonth month) {
        return date != null && YearMonth.from(date).equals(month);
    }

    public static boolean isDistributorActive(LocalDate exclusionDate, LocalDate today) {
        return exclusionDate == null || exclusionDate.isAfter(today);
    }

    public static void requireRange(LocalDate from, LocalDate to) {
        if (from == null || to == null) {
            throw new IllegalArgumentException("Indica el rango de fechas.");
        }
        if (from.isAfter(to)) {
            throw new IllegalArgumentException("La fecha inicial no puede ser posterior a la final.");
        }
    }

    public static YearMonth requirePeriod(String period) {
        if (period == null || !period.matches("\\d{4}-(0[1-9]|1[0-2])")) {
            throw new IllegalArgumentException("El periodo debe tener la forma AAAA-MM.");
        }
        return YearMonth.parse(period);
    }

    public static String formatDay(LocalDate date) {
        return date == null ? "" : DAY.format(date);
    }

    public static String formatIso(LocalDate date) {
        return date == null ? "" : ISO_DAY.format(date);
    }

    public static String compactRif(String rif) {
        if (rif == null) {
            return "";
        }
        return rif.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }

    public static boolean sameRif(String left, String right) {
        String a = compactRif(left);
        String b = compactRif(right);
        return !a.isEmpty() && a.equals(b);
    }
}
