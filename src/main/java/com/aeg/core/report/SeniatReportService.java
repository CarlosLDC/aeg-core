package com.aeg.core.report;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aeg.core.branch.Branch;
import com.aeg.core.client.Client;
import com.aeg.core.commercial.FacturaEmitidaItemRepository;
import com.aeg.core.company.Company;
import com.aeg.core.company.OrganizationType;
import com.aeg.core.distributor.Distributor;
import com.aeg.core.distributor.DistributorRepository;
import com.aeg.core.fiscalbook.AegManufacturerProfile;
import com.aeg.core.inspection.AnnualInspection;
import com.aeg.core.inspection.AnnualInspectionRepository;
import com.aeg.core.printer.Printer;
import com.aeg.core.printer.PrinterRepository;
import com.aeg.core.printer.PrinterStatus;
import com.aeg.core.report.ReportRows.DistributorRow;
import com.aeg.core.report.ReportRows.EnajenacionRow;
import com.aeg.core.report.ReportRows.InspectionRow;
import com.aeg.core.report.ReportRows.InventoryCounts;
import com.aeg.core.report.ReportRows.SoftwareRow;
import com.aeg.core.report.ReportRows.SparePartRow;
import com.aeg.core.report.ReportRows.TransmissionRow;
import com.aeg.core.report.TransmissionSelection.VisitMark;
import com.aeg.core.software.Software;
import com.aeg.core.software.SoftwareRepository;
import com.aeg.core.sparepart.SparePart;
import com.aeg.core.sparepart.SparePartRepository;
import com.aeg.core.technicalservice.TechnicalServiceVisit;
import com.aeg.core.technicalservice.TechnicalServiceVisitRepository;

@Service
public class SeniatReportService {

    private static final List<PrinterStatus> DISPOSED = List.of(PrinterStatus.ENAJENADA, PrinterStatus.A_CREDITO);

    private final PrinterRepository printerRepository;
    private final DistributorRepository distributorRepository;
    private final AnnualInspectionRepository annualInspectionRepository;
    private final TechnicalServiceVisitRepository technicalServiceVisitRepository;
    private final SoftwareRepository softwareRepository;
    private final SparePartRepository sparePartRepository;
    private final ReportParametersRepository reportParametersRepository;
    private final FacturaEmitidaItemRepository facturaEmitidaItemRepository;

    public SeniatReportService(
            PrinterRepository printerRepository,
            DistributorRepository distributorRepository,
            AnnualInspectionRepository annualInspectionRepository,
            TechnicalServiceVisitRepository technicalServiceVisitRepository,
            SoftwareRepository softwareRepository,
            SparePartRepository sparePartRepository,
            ReportParametersRepository reportParametersRepository) {
        this(printerRepository, distributorRepository, annualInspectionRepository,
                technicalServiceVisitRepository, softwareRepository, sparePartRepository,
                reportParametersRepository, null);
    }

    @Autowired
    public SeniatReportService(
            PrinterRepository printerRepository,
            DistributorRepository distributorRepository,
            AnnualInspectionRepository annualInspectionRepository,
            TechnicalServiceVisitRepository technicalServiceVisitRepository,
            SoftwareRepository softwareRepository,
            SparePartRepository sparePartRepository,
            ReportParametersRepository reportParametersRepository,
            FacturaEmitidaItemRepository facturaEmitidaItemRepository) {
        this.printerRepository = printerRepository;
        this.distributorRepository = distributorRepository;
        this.annualInspectionRepository = annualInspectionRepository;
        this.technicalServiceVisitRepository = technicalServiceVisitRepository;
        this.softwareRepository = softwareRepository;
        this.sparePartRepository = sparePartRepository;
        this.reportParametersRepository = reportParametersRepository;
        this.facturaEmitidaItemRepository = facturaEmitidaItemRepository;
    }

    @Transactional(readOnly = true)
    public int customsInventory() {
        return reportParametersRepository.findById((short) 1)
                .map(ReportParameters::getCustomsInventory)
                .orElse(0);
    }

    @Transactional
    public byte[] weekly(LocalDate from, LocalDate to, Integer customs) {
        ReportWindows.requireRange(from, to);
        int resolvedCustoms = resolveCustoms(customs);
        List<EnajenacionRow> sales = disposedRows().stream()
                .filter(row -> ReportWindows.inInclusiveRange(row.operationDate(), from, to))
                .sorted(byDateThenSerial())
                .toList();
        return WeeklyReportWorkbook.write(from, to, sales, inventory(resolvedCustoms), activeDistributors());
    }

    @Transactional(readOnly = true)
    public byte[] monthly(String period) {
        YearMonth month = ReportWindows.requirePeriod(period);
        List<EnajenacionRow> sales = disposedRows().stream()
                .filter(row -> ReportWindows.inMonth(row.operationDate(), month))
                .toList();
        String xml = MonthlyReportXml.write(MonthlyReportGroups.group(sales), month.toString());
        return xml.getBytes(StandardCharsets.UTF_8);
    }

    @Transactional(readOnly = true)
    public byte[] seniat() {
        List<EnajenacionRow> equipment = disposedRows().stream()
                .sorted(Comparator.comparing(EnajenacionRow::fiscalSerial, Comparator.nullsLast(String::compareTo)))
                .toList();
        return SeniatReportWorkbook.write(
                equipment,
                inspections(),
                spareParts(),
                transmission(equipment),
                activeDistributors(),
                softwareRows());
    }

    private int resolveCustoms(Integer customs) {
        ReportParameters row = reportParametersRepository.findById((short) 1)
                .orElseGet(ReportParameters::defaults);
        if (customs == null) {
            return row.getCustomsInventory();
        }
        if (customs < 0) {
            throw new IllegalArgumentException("El inventario en aduanas no puede ser negativo.");
        }
        row.setCustomsInventory(customs);
        reportParametersRepository.save(row);
        return customs;
    }

    private List<EnajenacionRow> disposedRows() {
        Map<Long, String> emittedInvoiceNumbers = loadEmittedInvoiceNumbers();
        return printerRepository.findDisposedForReports(DISPOSED).stream()
                .map(printer -> toRow(printer, emittedInvoiceNumbers))
                .toList();
    }

    private Map<Long, String> loadEmittedInvoiceNumbers() {
        if (facturaEmitidaItemRepository == null) {
            return Map.of();
        }
        Map<Long, String> map = new HashMap<>();
        List<Object[]> rows = facturaEmitidaItemRepository.findBilledInvoiceNumbersByPrinterId();
        if (rows != null) {
            for (Object[] row : rows) {
                if (row != null && row.length >= 2 && row[0] instanceof Number printerId && row[1] instanceof String number) {
                    map.putIfAbsent(printerId.longValue(), number);
                }
            }
        }
        return map;
    }

    private InventoryCounts inventory(int customs) {
        long warehouse = printerRepository.countByStatus(PrinterStatus.DE_FABRICA)
                + printerRepository.countByStatus(PrinterStatus.SIN_ASIGNAR);
        long atDistributors = printerRepository.countByStatus(PrinterStatus.ASIGNADA)
                + printerRepository.countByStatus(PrinterStatus.EN_CONSIGNACION);
        return new InventoryCounts(warehouse, atDistributors, customs);
    }

    private List<SparePartRow> spareParts() {
        return sparePartRepository.findAllByOrderByCodeAsc().stream()
                .map(SeniatReportService::toSparePart)
                .toList();
    }

    private List<TransmissionRow> transmission(List<EnajenacionRow> equipment) {
        List<VisitMark> visits = technicalServiceVisitRepository.findAllForReport().stream()
                .map(visit -> new VisitMark(
                        serialOf(visit.getPrinter()),
                        visit.getFinalZReport(),
                        visit.getFinalZDate(),
                        visit.getId() == null ? 0L : visit.getId()))
                .toList();
        return TransmissionSelection.select(equipment, visits);
    }

    private List<DistributorRow> activeDistributors() {
        LocalDate today = LocalDate.now(ReportWindows.ZONE);
        return distributorRepository.findAllWithBranchAndCompany().stream()
                .filter(distributor -> ReportWindows.isDistributorActive(distributor.getExclusionDate(), today))
                .map(SeniatReportService::toDistributor)
                .sorted(Comparator.comparing(DistributorRow::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private List<InspectionRow> inspections() {
        List<InspectionRow> rows = new ArrayList<>();
        for (AnnualInspection inspection : annualInspectionRepository.findAllForReport()) {
            rows.add(new InspectionRow(
                    serialOf(inspection.getPrinter()),
                    "01",
                    "Inspección anual",
                    inspection.getInspectionDate(),
                    inspection.getInspectorUser() == null ? "" : ReportSheets.blank(inspection.getInspectorUser().getName()),
                    ReportSheets.blank(inspection.getNotes())));
        }
        for (TechnicalServiceVisit visit : technicalServiceVisitRepository.findAllForReport()) {
            rows.add(new InspectionRow(
                    serialOf(visit.getPrinter()),
                    "02",
                    "Servicio técnico",
                    visit.getRequestDate(),
                    visit.getReviewedByUser() == null ? "" : ReportSheets.blank(visit.getReviewedByUser().getName()),
                    ReportSheets.blank(visit.getNotes())));
        }
        rows.sort(Comparator
                .comparing(InspectionRow::date, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(InspectionRow::serial, Comparator.nullsLast(String::compareTo)));
        return rows;
    }

    private List<SoftwareRow> softwareRows() {
        return softwareRepository.findAll().stream()
                .map(SeniatReportService::toSoftware)
                .sorted(Comparator.comparing(SoftwareRow::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private static EnajenacionRow toRow(Printer printer, Map<Long, String> emittedInvoiceNumbers) {
        Client client = printer.getClient();
        Branch clientBranch = client == null ? null : client.getBranch();
        Company clientCompany = clientBranch == null ? null : clientBranch.getCompany();
        Distributor distributor = printer.getDistributor();
        Branch distributorBranch = distributor == null ? null : distributor.getBranch();
        Company distributorCompany = distributorBranch == null ? null : distributorBranch.getCompany();
        String distributorRif = distributorCompany == null ? "" : ReportSheets.blank(distributorCompany.getRif());
        boolean factory = distributorCompany != null
                && distributorCompany.getOrganizationType() == OrganizationType.FACTORY;
        boolean direct = distributor == null
                || factory
                || ReportWindows.sameRif(distributorRif, AegManufacturerProfile.RIF);
        String emittedNumber = printer.getId() != null ? emittedInvoiceNumbers.get(printer.getId()) : null;
        String invoice = emittedNumber != null && !emittedNumber.isBlank()
                ? ReportSheets.blank(emittedNumber)
                : (printer.getFacturaComercial() == null
                        ? ""
                        : ReportSheets.blank(printer.getFacturaComercial().getNumeroFactura()));
        return new EnajenacionRow(
                ReportSheets.blank(printer.getFiscalSerial()),
                printer.getModel() == null ? "" : ReportSheets.blank(printer.getModel().getModelCode()),
                ReportWindows.operationDate(printer.getInstallationDate(), printer.getEnajenacionAutorizadaAt()),
                clientCompany == null ? "" : ReportSheets.blank(clientCompany.getBusinessName()),
                clientCompany == null ? "" : ReportSheets.blank(clientCompany.getRif()),
                clientBranch == null ? "" : ReportSheets.blank(clientBranch.getAddress()),
                clientBranch == null ? "" : ReportSheets.blank(clientBranch.getState()),
                distributorCompany == null ? "" : ReportSheets.blank(distributorCompany.getBusinessName()),
                distributorRif,
                direct,
                printer.getFinalSalePrice(),
                invoice);
    }

    private static DistributorRow toDistributor(Distributor distributor) {
        Branch branch = distributor.getBranch();
        Company company = branch == null ? null : branch.getCompany();
        return new DistributorRow(
                company == null ? "" : ReportSheets.blank(company.getBusinessName()),
                company == null ? "" : ReportSheets.blank(company.getRif()),
                branch == null ? "" : ReportSheets.blank(branch.getCity()),
                branch == null ? "" : ReportSheets.blank(branch.getState()),
                branch == null ? "" : ReportSheets.blank(branch.getAddress()),
                branch == null ? "" : ReportSheets.blank(branch.getPhone()));
    }

    private static SoftwareRow toSoftware(Software software) {
        LocalDate integrated = software.getCreatedAt() == null
                ? null
                : software.getCreatedAt().atZoneSameInstant(ReportWindows.ZONE).toLocalDate();
        return new SoftwareRow(
                ReportSheets.blank(software.getName()),
                ReportSheets.blank(software.getDeveloperName()),
                ReportSheets.blank(software.getDeveloperRif()),
                ReportSheets.blank(software.getVersion()),
                integrated,
                join(software.getOperatingSystems()),
                join(software.getProgrammingLanguages()),
                ReportSheets.blank(software.getContactName()),
                ReportSheets.blank(software.getContactEmail()),
                ReportSheets.blank(software.getContactPhone()));
    }

    private static SparePartRow toSparePart(SparePart part) {
        return new SparePartRow(
                ReportSheets.blank(part.getCode()),
                ReportSheets.blank(part.getDescription()),
                part.getQuantity(),
                ReportSheets.blank(part.getUnit()),
                ReportSheets.blank(part.getNotes()));
    }

    private static String join(List<String> values) {
        if (values == null || values.isEmpty()) {
            return "";
        }
        return String.join(", ", values);
    }

    private static String serialOf(Printer printer) {
        return printer == null ? "" : ReportSheets.blank(printer.getFiscalSerial());
    }

    private static Comparator<EnajenacionRow> byDateThenSerial() {
        return Comparator
                .comparing(EnajenacionRow::operationDate, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(EnajenacionRow::fiscalSerial, Comparator.nullsLast(String::compareTo));
    }
}
