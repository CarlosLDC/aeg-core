package com.aeg.core.report;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.aeg.core.company.Company;
import com.aeg.core.report.ReportRows.DistributorGroup;
import com.aeg.core.report.ReportRows.EnajenacionRow;
import com.aeg.core.report.ReportRows.MonthlyDeclaration;
import com.aeg.core.report.ReportRows.MonthlyUser;

public final class MonthlyReportGroups {

    private MonthlyReportGroups() {
    }

    public static MonthlyDeclaration group(List<EnajenacionRow> rows) {
        List<EnajenacionRow> ordered = rows.stream()
                .sorted(Comparator
                        .comparing(EnajenacionRow::operationDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(EnajenacionRow::fiscalSerial, Comparator.nullsLast(String::compareTo)))
                .toList();

        List<MonthlyUser> direct = new ArrayList<>();
        Map<String, List<MonthlyUser>> byDistributor = new LinkedHashMap<>();
        for (EnajenacionRow row : ordered) {
            MonthlyUser user = new MonthlyUser(
                    ReportSheets.blank(row.clientRif()),
                    ReportSheets.blank(row.fiscalSerial()),
                    row.operationDate());
            if (row.directSale()) {
                direct.add(user);
                continue;
            }
            String rif = row.distributorRif() == null || row.distributorRif().isBlank()
                    ? ""
                    : Company.toStandardRif(row.distributorRif());
            byDistributor.computeIfAbsent(rif, key -> new ArrayList<>()).add(user);
        }

        List<DistributorGroup> groups = byDistributor.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> new DistributorGroup(entry.getKey(), List.copyOf(entry.getValue())))
                .toList();
        return new MonthlyDeclaration(List.copyOf(direct), groups);
    }
}
