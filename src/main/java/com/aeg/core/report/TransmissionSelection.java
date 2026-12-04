package com.aeg.core.report;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.aeg.core.report.ReportRows.EnajenacionRow;
import com.aeg.core.report.ReportRows.TransmissionRow;

public final class TransmissionSelection {

    public record VisitMark(String serial, Integer reportNumber, OffsetDateTime reportedAt, long visitId) {
    }

    private TransmissionSelection() {
    }

    public static List<TransmissionRow> select(List<EnajenacionRow> equipment, List<VisitMark> visits) {
        Map<String, VisitMark> latest = new HashMap<>();
        for (VisitMark visit : visits) {
            String key = serialKey(visit.serial());
            if (key.isEmpty() || visit.reportNumber() == null) {
                continue;
            }
            VisitMark current = latest.get(key);
            if (current == null || newer(visit, current)) {
                latest.put(key, visit);
            }
        }
        return equipment.stream()
                .map(row -> {
                    VisitMark mark = latest.get(serialKey(row.fiscalSerial()));
                    LocalDate date = mark == null || mark.reportedAt() == null
                            ? null
                            : mark.reportedAt().atZoneSameInstant(ReportWindows.ZONE).toLocalDate();
                    return new TransmissionRow(
                            row.fiscalSerial(),
                            row.modelCode(),
                            mark == null ? null : mark.reportNumber(),
                            date);
                })
                .toList();
    }

    private static boolean newer(VisitMark candidate, VisitMark current) {
        if (candidate.reportedAt() == null && current.reportedAt() == null) {
            return candidate.visitId() > current.visitId();
        }
        if (candidate.reportedAt() == null) {
            return false;
        }
        if (current.reportedAt() == null) {
            return true;
        }
        int compared = candidate.reportedAt().compareTo(current.reportedAt());
        if (compared != 0) {
            return compared > 0;
        }
        return candidate.visitId() > current.visitId();
    }

    private static String serialKey(String serial) {
        return serial == null ? "" : serial.trim().toUpperCase(Locale.ROOT);
    }
}
