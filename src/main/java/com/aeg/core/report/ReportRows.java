package com.aeg.core.report;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class ReportRows {

    private ReportRows() {
    }

    public record EnajenacionRow(
            String fiscalSerial,
            String modelCode,
            LocalDate operationDate,
            String clientName,
            String clientRif,
            String clientAddress,
            String clientState,
            String distributorName,
            String distributorRif,
            boolean directSale,
            BigDecimal salePrice,
            String invoiceNumber) {

        public static EnajenacionRow sale(
                String serial,
                LocalDate date,
                String state,
                String distributorName,
                String distributorRif,
                boolean directSale,
                BigDecimal price,
                String clientName,
                String clientRif) {
            return new EnajenacionRow(
                    serial,
                    "GRA",
                    date,
                    clientName,
                    clientRif,
                    "",
                    state,
                    distributorName,
                    distributorRif,
                    directSale,
                    price,
                    "");
        }
    }

    public record DistributorRow(
            String name,
            String rif,
            String city,
            String state,
            String address,
            String phone) {
    }

    public record InspectionRow(
            String serial,
            String typeCode,
            String typeDescription,
            LocalDate date,
            String technician,
            String notes) {
    }

    public record SoftwareRow(
            String name,
            String developerName,
            String developerRif,
            String version,
            LocalDate integratedOn,
            String operatingSystems,
            String languages) {
    }

    public record InventoryCounts(long warehouse, long atDistributors) {
    }

    public record MonthlyUser(String rif, String serial, LocalDate operationDate) {
    }

    public record DistributorGroup(String rif, List<MonthlyUser> users) {
    }

    public record MonthlyDeclaration(List<MonthlyUser> directUsers, List<DistributorGroup> distributors) {
    }
}
