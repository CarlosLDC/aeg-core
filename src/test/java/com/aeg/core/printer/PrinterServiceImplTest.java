package com.aeg.core.printer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import com.aeg.core.branch.Branch;
import com.aeg.core.client.ClientRepository;
import com.aeg.core.commercial.CommercialInvoiceService;
import com.aeg.core.commercial.FacturaComercial;
import com.aeg.core.commercial.FacturaComercialRepository;
import com.aeg.core.commercial.PagoComercialRepository;
import com.aeg.core.commercial.dto.CommercialInvoiceRequest;
import com.aeg.core.company.Company;
import com.aeg.core.distributor.Distributor;
import com.aeg.core.distributor.DistributorRepository;
import com.aeg.core.enajenacion.mqtt.EnajenacionMqttOrchestrator;
import com.aeg.core.firmware.FirmwareRepository;
import com.aeg.core.inspection.AnnualInspectionRepository;
import com.aeg.core.organization.OrganizationCapabilityService;
import com.aeg.core.printer.dto.AssignmentPaymentRequest;
import com.aeg.core.printer.dto.PrinterBatchAssignRequest;
import com.aeg.core.printer.dto.PrinterBatchAssignResponse;
import com.aeg.core.printer.dto.PrinterDeleteImpactResponse;
import com.aeg.core.printer.dto.PrinterEnajenacionAuthorizeRequest;
import com.aeg.core.printer.dto.PrinterRequest;
import com.aeg.core.printer.dto.PrinterResponse;
import com.aeg.core.printermodel.PrinterModel;
import com.aeg.core.printermodel.PrinterModelRepository;
import com.aeg.core.seal.SealRepository;
import com.aeg.core.security.Role;
import com.aeg.core.security.SecurityScopeService;
import com.aeg.core.security.User;
import com.aeg.core.software.Software;
import com.aeg.core.software.SoftwareRepository;
import com.aeg.core.technicalservice.TechnicalServiceVisitRepository;

class PrinterServiceImplTest {

    private PrinterRepository repository;
    private PrinterModelRepository modelRepository;
    private SoftwareRepository softwareRepository;
    private FirmwareRepository firmwareRepository;
    private DistributorRepository distributorRepository;
    private ClientRepository clientRepository;
    private SealRepository sealRepository;
    private AnnualInspectionRepository annualInspectionRepository;
    private TechnicalServiceVisitRepository technicalServiceVisitRepository;
    private SecurityScopeService securityScope;
    private OrganizationCapabilityService organizationCapability;
    private PrinterServiceImpl service;

    private User distributorUser;
    private Printer printer;

    @BeforeEach
    void setup() {
        repository = mock(PrinterRepository.class);
        modelRepository = mock(PrinterModelRepository.class);
        softwareRepository = mock(SoftwareRepository.class);
        firmwareRepository = mock(FirmwareRepository.class);
        distributorRepository = mock(DistributorRepository.class);
        clientRepository = mock(ClientRepository.class);
        sealRepository = mock(SealRepository.class);
        annualInspectionRepository = mock(AnnualInspectionRepository.class);
        technicalServiceVisitRepository = mock(TechnicalServiceVisitRepository.class);
        securityScope = mock(SecurityScopeService.class);
        organizationCapability = mock(OrganizationCapabilityService.class);

        distributorUser = new User();
        distributorUser.setId(10L);
        distributorUser.setRole(Role.DISTRIBUTOR);
        distributorUser.setDistributorId(5L);
        when(securityScope.currentUser()).thenReturn(distributorUser);

        printer = new Printer();
        printer.setId(1L);
        printer.setFiscalSerial("ABC1234567");
        printer.setStatus(PrinterStatus.ASIGNADA);
        when(repository.findById(1L)).thenReturn(Optional.of(printer));
        when(repository.save(any(Printer.class))).thenAnswer(inv -> inv.getArgument(0));

        service = new PrinterServiceImpl(
                repository,
                modelRepository,
                softwareRepository,
                firmwareRepository,
                distributorRepository,
                clientRepository,
                sealRepository,
                annualInspectionRepository,
                technicalServiceVisitRepository,
                securityScope,
                organizationCapability);
    }

    @Test
    void update_distributorThrowsAccessDenied() {
        PrinterRequest request = new PrinterRequest(
                1L, 77L, null, 5L, "ABC1234567", null, true, null, null, null,
                PrinterStatus.ASIGNADA, null, null);

        assertThatThrownBy(() -> service.update(1L, request))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Distributors cannot edit printer records");
    }

    @Test
    void updateSoftware_distributorCanAssignExistingSoftware() {
        Software software = new Software();
        software.setId(77L);
        software.setName("Sistema Contable");
        software.setVersion("1.0.0");
        when(softwareRepository.findById(77L)).thenReturn(Optional.of(software));

        PrinterResponse response = service.updateSoftware(1L, 77L);

        assertThat(response).isNotNull();
        assertThat(printer.getSoftware()).isEqualTo(software);
        verify(repository).save(printer);
    }

    @Test
    void updateSoftware_distributorCanClearSoftware() {
        Software software = new Software();
        software.setId(77L);
        printer.setSoftware(software);

        PrinterResponse response = service.updateSoftware(1L, null);

        assertThat(response).isNotNull();
        assertThat(printer.getSoftware()).isNull();
        verify(repository).save(printer);
    }

    @Test
    void create_boxWith8Printers_throwsIllegalArgumentException() {
        com.aeg.core.inventorybox.InventoryBoxRepository boxRepo = mock(com.aeg.core.inventorybox.InventoryBoxRepository.class);
        User adminUser = new User();
        adminUser.setId(1L);
        adminUser.setRole(Role.ADMIN);
        when(securityScope.currentUser()).thenReturn(adminUser);

        com.aeg.core.printermodel.PrinterModel model = new com.aeg.core.printermodel.PrinterModel();
        model.setId(1L);
        model.setSerialPrefix("ABC");
        when(modelRepository.findById(1L)).thenReturn(Optional.of(model));

        when(repository.existsByFiscalSerialIgnoreCase("ABC1234567")).thenReturn(false);
        when(repository.countByBox_Id(10L)).thenReturn(8L);

        PrinterServiceImpl adminService = new PrinterServiceImpl(
                repository,
                modelRepository,
                softwareRepository,
                firmwareRepository,
                distributorRepository,
                clientRepository,
                sealRepository,
                annualInspectionRepository,
                technicalServiceVisitRepository,
                securityScope,
                organizationCapability,
                null,
                null,
                boxRepo);

        PrinterRequest request = new PrinterRequest(
                1L, null, null, null, "ABC1234567", null, false, null, null, null,
                null, PrinterStatus.SIN_ASIGNAR, null, null, 10L);

        assertThatThrownBy(() -> adminService.create(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ya tiene el límite máximo de 8 impresoras");
    }

    @Test
    void authorizeEnajenacion_withExistingInvoice_linksWithoutMutatingInvoice() throws Exception {
        User adminUser = adminUser();
        when(securityScope.currentUser()).thenReturn(adminUser);

        printer.setStatus(PrinterStatus.EN_CONSIGNACION);
        printer.setEnajenacionAutorizada(false);

        FacturaComercial existing = invoiceWithId(44L, "FAC-044", "CONSIGNACION", "PENDIENTE_PAGO");
        FacturaComercialRepository facturaRepo = mock(FacturaComercialRepository.class);
        CommercialInvoiceService invoiceService = mock(CommercialInvoiceService.class);
        PagoComercialRepository pagoRepo = mock(PagoComercialRepository.class);
        when(facturaRepo.findById(44L)).thenReturn(Optional.of(existing));

        PrinterServiceImpl adminService = adminPrinterService(facturaRepo, invoiceService, pagoRepo);

        PrinterResponse response = adminService.authorizeEnajenacion(
                1L,
                new PrinterEnajenacionAuthorizeRequest(4, new BigDecimal("480.00"), 44L, null));

        assertThat(printer.getEnajenacionAutorizada()).isTrue();
        assertThat(printer.getFacturaComercial()).isSameAs(existing);
        assertThat(existing.getModalidad()).isEqualTo("CONSIGNACION");
        assertThat(existing.getEstadoCobro()).isEqualTo("PENDIENTE_PAGO");
        assertThat(response.facturaComercialId()).isEqualTo(44L);
        assertThat(response.facturaComercialNumero()).isEqualTo("FAC-044");
        assertThat(response.facturaComercialModalidad()).isEqualTo("CONSIGNACION");
        assertThat(response.facturaComercialEstadoCobro()).isEqualTo("PENDIENTE_PAGO");
        verify(invoiceService, never()).createEntity(any());
    }

    @Test
    void authorizeEnajenacion_withNewCommercialInvoice_createsAndLinksInvoice() throws Exception {
        User adminUser = adminUser();
        when(securityScope.currentUser()).thenReturn(adminUser);

        printer.setStatus(PrinterStatus.EN_CONSIGNACION);
        printer.setEnajenacionAutorizada(false);

        CommercialInvoiceRequest newInvReq = CommercialInvoiceRequest.builder()
                .numeroFactura("FAC-900")
                .empresaId(7L)
                .modalidad("VENTA")
                .estadoCobro("PENDIENTE_PAGO")
                .build();
        FacturaComercial created = invoiceWithId(90L, "FAC-900", "VENTA", "PENDIENTE_PAGO");

        FacturaComercialRepository facturaRepo = mock(FacturaComercialRepository.class);
        CommercialInvoiceService invoiceService = mock(CommercialInvoiceService.class);
        PagoComercialRepository pagoRepo = mock(PagoComercialRepository.class);
        when(invoiceService.createEntity(newInvReq)).thenReturn(created);

        PrinterServiceImpl adminService = adminPrinterService(facturaRepo, invoiceService, pagoRepo);

        PrinterResponse response = adminService.authorizeEnajenacion(
                1L,
                new PrinterEnajenacionAuthorizeRequest(6, new BigDecimal("600.00"), null, newInvReq));

        assertThat(printer.getFacturaComercial()).isSameAs(created);
        assertThat(response.facturaComercialId()).isEqualTo(90L);
        assertThat(response.facturaComercialNumero()).isEqualTo("FAC-900");
        verify(invoiceService).createEntity(newInvReq);
    }

    @Test
    void authorizeEnajenacion_rejectsMissingInvoice() {
        when(securityScope.currentUser()).thenReturn(adminUser());
        printer.setStatus(PrinterStatus.EN_CONSIGNACION);
        printer.setEnajenacionAutorizada(false);

        PrinterServiceImpl adminService = adminPrinterService(
                mock(FacturaComercialRepository.class),
                mock(CommercialInvoiceService.class),
                mock(PagoComercialRepository.class));

        assertThatThrownBy(() -> adminService.authorizeEnajenacion(
                1L,
                new PrinterEnajenacionAuthorizeRequest(3, null, null, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .satisfies(ex -> assertThat(ex.getMessage()).doesNotContain("ya "));
    }

    @Test
    void authorizeEnajenacion_rejectsBothExistingAndNewInvoice() {
        when(securityScope.currentUser()).thenReturn(adminUser());
        printer.setStatus(PrinterStatus.EN_CONSIGNACION);
        printer.setEnajenacionAutorizada(false);

        PrinterServiceImpl adminService = adminPrinterService(
                mock(FacturaComercialRepository.class),
                mock(CommercialInvoiceService.class),
                mock(PagoComercialRepository.class));

        CommercialInvoiceRequest newInvReq = CommercialInvoiceRequest.builder()
                .numeroFactura("FAC-901")
                .empresaId(7L)
                .modalidad("VENTA")
                .estadoCobro("PENDIENTE_PAGO")
                .build();

        assertThatThrownBy(() -> adminService.authorizeEnajenacion(
                1L,
                new PrinterEnajenacionAuthorizeRequest(3, null, 44L, newInvReq)))
                .isInstanceOf(IllegalArgumentException.class)
                .satisfies(ex -> assertThat(ex.getMessage()).doesNotContain("ya "));
    }

    @Test
    void authorizeEnajenacion_rejectsNonAdmin() {
        when(securityScope.currentUser()).thenReturn(distributorUser);
        PrinterServiceImpl distService = adminPrinterService(
                mock(FacturaComercialRepository.class),
                mock(CommercialInvoiceService.class),
                mock(PagoComercialRepository.class));

        assertThatThrownBy(() -> distService.authorizeEnajenacion(
                1L,
                new PrinterEnajenacionAuthorizeRequest(3, null, 44L, null)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void authorizeEnajenacion_rejectsNonConsignmentPrinter() {
        when(securityScope.currentUser()).thenReturn(adminUser());
        printer.setStatus(PrinterStatus.ASIGNADA);

        PrinterServiceImpl adminService = adminPrinterService(
                mock(FacturaComercialRepository.class),
                mock(CommercialInvoiceService.class),
                mock(PagoComercialRepository.class));

        assertThatThrownBy(() -> adminService.authorizeEnajenacion(
                1L,
                new PrinterEnajenacionAuthorizeRequest(3, null, 44L, null)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void update_rollbackToSinAsignarClearsFacturaComercial() throws Exception {
        when(securityScope.currentUser()).thenReturn(adminUser());
        PrinterModel model = new PrinterModel();
        model.setId(1L);
        model.setSerialPrefix("ABC");
        when(modelRepository.findById(1L)).thenReturn(Optional.of(model));

        FacturaComercial existingInvoice = invoiceWithId(44L, "FAC-044", "CONSIGNACION", "PENDIENTE_PAGO");
        printer.setStatus(PrinterStatus.EN_CONSIGNACION);
        printer.setEnajenacionAutorizada(true);
        printer.setCreditInstallments(4);
        printer.setFacturaComercial(existingInvoice);

        PrinterServiceImpl adminService = adminPrinterService(
                mock(FacturaComercialRepository.class),
                mock(CommercialInvoiceService.class),
                mock(PagoComercialRepository.class));

        PrinterRequest rollbackReq = new PrinterRequest(
                1L, null, null, null, "ABC1234567", null, false, null, null, null,
                null, PrinterStatus.SIN_ASIGNAR, null, null, null, null);

        PrinterResponse response = adminService.update(1L, rollbackReq);

        assertThat(printer.getFacturaComercial()).isNull();
        assertThat(printer.getEnajenacionAutorizada()).isFalse();
        assertThat(printer.getCreditInstallments()).isNull();
        assertThat(response.facturaComercialId()).isNull();
    }

    @Test
    void update_withExplicitFacturaLinksInvoice_andNullPreservesExistingFactura() throws Exception {
        when(securityScope.currentUser()).thenReturn(adminUser());
        PrinterModel model = new PrinterModel();
        model.setId(1L);
        model.setSerialPrefix("ABC");
        when(modelRepository.findById(1L)).thenReturn(Optional.of(model));

        Distributor distributor = new Distributor();
        distributor.setId(5L);
        when(distributorRepository.findById(5L)).thenReturn(Optional.of(distributor));

        FacturaComercial invoice = invoiceWithId(44L, "FAC-044", "VENTA", "PENDIENTE_PAGO");
        FacturaComercialRepository facturaRepo = mock(FacturaComercialRepository.class);
        when(facturaRepo.findById(44L)).thenReturn(Optional.of(invoice));

        PrinterServiceImpl adminService = adminPrinterService(
                facturaRepo,
                mock(CommercialInvoiceService.class),
                mock(PagoComercialRepository.class));

        printer.setStatus(PrinterStatus.SIN_ASIGNAR);
        PrinterRequest assignReq = new PrinterRequest(
                1L, null, null, 5L, "ABC1234567", null, false, null, null, null,
                null, PrinterStatus.EN_CONSIGNACION, null, null, null, 44L);
        PrinterResponse assigned = adminService.update(1L, assignReq);

        assertThat(printer.getFacturaComercial()).isSameAs(invoice);
        assertThat(assigned.facturaComercialId()).isEqualTo(44L);

        // Editing without specifying facturaComercialId (null) preserves existing invoice
        PrinterRequest editWithoutInvoice = new PrinterRequest(
                1L, null, null, 5L, "ABC1234567", null, false, null, null, null,
                null, PrinterStatus.EN_CONSIGNACION, null, null, null, null);
        PrinterResponse edited = adminService.update(1L, editWithoutInvoice);

        assertThat(printer.getFacturaComercial()).isSameAs(invoice);
        assertThat(edited.facturaComercialId()).isEqualTo(44L);
    }

    @Test
    void update_assignmentCreatesOrderForPaidUnpaidAndCredit() throws Exception {
        when(securityScope.currentUser()).thenReturn(adminUser());
        PrinterModel model = new PrinterModel();
        model.setId(1L);
        model.setSerialPrefix("ABC");
        when(modelRepository.findById(1L)).thenReturn(Optional.of(model));

        Company company = new Company();
        company.setId(9L);
        Branch branch = new Branch();
        branch.setCompany(company);
        Distributor distributor = new Distributor();
        distributor.setId(5L);
        distributor.setBranch(branch);
        when(distributorRepository.findById(5L)).thenReturn(Optional.of(distributor));

        CommercialInvoiceService invoiceService = mock(CommercialInvoiceService.class);
        PagoComercialRepository pagoRepo = mock(PagoComercialRepository.class);

        PrinterServiceImpl adminService = adminPrinterService(
                mock(FacturaComercialRepository.class),
                invoiceService,
                pagoRepo);

        printer.setStatus(PrinterStatus.SIN_ASIGNAR);
        adminService.update(1L, assignmentRequest(true, List.of()));
        assertThat(printer.getStatus()).isEqualTo(PrinterStatus.ASIGNADA);
        assertThat(printer.getPaid()).isTrue();
        assertThat(printer.getFacturaComercial()).isNull();

        printer.setStatus(PrinterStatus.SIN_ASIGNAR);
        printer.setDistributor(null);
        printer.setFacturaComercial(null);
        adminService.update(1L, assignmentRequest(false, List.of()));
        assertThat(printer.getStatus()).isEqualTo(PrinterStatus.EN_CONSIGNACION);
        assertThat(printer.getPaid()).isFalse();
        assertThat(printer.getFacturaComercial()).isNull();

        verify(invoiceService, never()).createEntity(any());
        verify(pagoRepo, never()).save(any());
    }

    private static PrinterRequest assignmentRequest(
            boolean paid,
            List<AssignmentPaymentRequest> payments) {
        return new PrinterRequest(
                1L,
                null,
                null,
                5L,
                "ABC1234567",
                null,
                paid,
                null,
                null,
                null,
                null,
                paid ? PrinterStatus.ASIGNADA : PrinterStatus.EN_CONSIGNACION,
                null,
                null,
                null,
                null,
                payments);
    }

    @Test
    void deleteImpact_includesNonBlockingCommercialInvoiceDependency() throws Exception {
        when(securityScope.currentUser()).thenReturn(adminUser());
        FacturaComercial invoice = invoiceWithId(44L, "FAC-044", "VENTA", "PAGADO");
        printer.setFacturaComercial(invoice);
        when(sealRepository.findByPrinter_Id(1L)).thenReturn(List.of());
        when(technicalServiceVisitRepository.findByPrinter_IdOrderByCreatedAtAsc(1L)).thenReturn(List.of());
        when(annualInspectionRepository.findByPrinter_IdOrderByCreatedAtAsc(1L)).thenReturn(List.of());

        PrinterServiceImpl adminService = adminPrinterService(
                mock(FacturaComercialRepository.class),
                mock(CommercialInvoiceService.class),
                mock(PagoComercialRepository.class));

        PrinterDeleteImpactResponse impact = adminService.deleteImpact(1L);

        assertThat(impact.requiresForce()).isFalse();
        assertThat(impact.dependencies())
                .anySatisfy(dep -> {
                    assertThat(dep.type()).isEqualTo("commercialInvoice");
                    assertThat(dep.id()).isEqualTo(44L);
                    assertThat(dep.label()).contains("FAC-044");
                });
        assertThat(impact.consequences())
                .anyMatch(c -> c.contains("factura comercial vinculada NO se eliminará"));
    }

    @Test
    void assignBatch_adminCreatesSinglePaidOrderAndPaymentForMultiplePrinters() throws Exception {
        when(securityScope.currentUser()).thenReturn(adminUser());

        Company company = new Company();
        company.setId(7L);
        Branch branch = new Branch();
        branch.setId(12L);
        branch.setCompany(company);
        Distributor dist = new Distributor();
        dist.setId(5L);
        dist.setBranch(branch);
        when(distributorRepository.findById(5L)).thenReturn(Optional.of(dist));

        Printer p1 = new Printer();
        p1.setId(101L);
        p1.setFiscalSerial("AEG0000101");
        p1.setStatus(PrinterStatus.SIN_ASIGNAR);
        Printer p2 = new Printer();
        p2.setId(102L);
        p2.setFiscalSerial("AEG0000102");
        p2.setStatus(PrinterStatus.SIN_ASIGNAR);
        when(repository.findById(101L)).thenReturn(Optional.of(p1));
        when(repository.findById(102L)).thenReturn(Optional.of(p2));
        when(repository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

        FacturaComercialRepository facturaRepo = mock(FacturaComercialRepository.class);
        CommercialInvoiceService invoiceService = mock(CommercialInvoiceService.class);
        PagoComercialRepository pagoRepo = mock(PagoComercialRepository.class);
        FacturaComercial created = invoiceWithId(55L, "ORD-55", "VENTA", "PAGADO");
        when(invoiceService.createEntity(any(CommercialInvoiceRequest.class))).thenReturn(created);

        PrinterServiceImpl batchService = adminPrinterService(facturaRepo, invoiceService, pagoRepo);

        PrinterBatchAssignResponse response = batchService.assignBatch(new PrinterBatchAssignRequest(
                List.of(101L, 102L),
                5L,
                null,
                "PAID",
                "ORD-55",
                new BigDecimal("1200.00"),
                List.of(new AssignmentPaymentRequest(
                        "ZELLE", "REF-99", new BigDecimal("1200.00"), "Cuenta AEG", LocalDate.of(2026, 12, 2), null))));

        assertThat(response.orderId()).isEqualTo(55L);
        assertThat(response.createdNewOrder()).isTrue();
        assertThat(response.assignedCount()).isEqualTo(2);
        assertThat(response.paymentsCreated()).isEqualTo(1);
        assertThat(p1.getStatus()).isEqualTo(PrinterStatus.ASIGNADA);
        assertThat(p1.getPaid()).isTrue();
        assertThat(p2.getStatus()).isEqualTo(PrinterStatus.ASIGNADA);
        assertThat(p2.getPaid()).isTrue();
        verify(invoiceService, times(1)).createEntity(any(CommercialInvoiceRequest.class));
        verify(pagoRepo, times(1)).save(any());
    }

    @Test
    void assignBatch_pendingOrderPlacesPrintersInConsignment() throws Exception {
        when(securityScope.currentUser()).thenReturn(adminUser());

        Company company = new Company();
        company.setId(7L);
        Branch branch = new Branch();
        branch.setCompany(company);
        Distributor dist = new Distributor();
        dist.setId(5L);
        dist.setBranch(branch);
        when(distributorRepository.findById(5L)).thenReturn(Optional.of(dist));

        Printer p1 = new Printer();
        p1.setId(201L);
        p1.setFiscalSerial("AEG0000201");
        p1.setStatus(PrinterStatus.SIN_ASIGNAR);
        when(repository.findById(201L)).thenReturn(Optional.of(p1));
        when(repository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

        FacturaComercialRepository facturaRepo = mock(FacturaComercialRepository.class);
        CommercialInvoiceService invoiceService = mock(CommercialInvoiceService.class);
        PagoComercialRepository pagoRepo = mock(PagoComercialRepository.class);
        FacturaComercial created = invoiceWithId(66L, null, "VENTA", "PAGO_PARCIAL");
        when(invoiceService.createEntity(any(CommercialInvoiceRequest.class))).thenReturn(created);

        PrinterServiceImpl batchService = adminPrinterService(facturaRepo, invoiceService, pagoRepo);

        PrinterBatchAssignResponse response = batchService.assignBatch(new PrinterBatchAssignRequest(
                List.of(201L),
                5L,
                null,
                "PENDING",
                null,
                null,
                List.of(new AssignmentPaymentRequest(
                        "BNC", "ABONO-1", new BigDecimal("250.00"), null, LocalDate.of(2026, 12, 2), null))));

        assertThat(response.orderCollectionStatus()).isEqualTo("PAGO_PARCIAL");
        assertThat(p1.getStatus()).isEqualTo(PrinterStatus.EN_CONSIGNACION);
        assertThat(p1.getPaid()).isFalse();
    }

    @Test
    void assignBatch_supportCanAttachToExistingPaidOrderButCannotCreatePaidOrder() throws Exception {
        User support = new User();
        support.setId(3L);
        support.setRole(Role.SUPPORT);
        when(securityScope.currentUser()).thenReturn(support);

        Company company = new Company();
        company.setId(7L);
        Branch branch = new Branch();
        branch.setCompany(company);
        Distributor dist = new Distributor();
        dist.setId(5L);
        dist.setBranch(branch);
        when(distributorRepository.findById(5L)).thenReturn(Optional.of(dist));

        Printer p1 = new Printer();
        p1.setId(301L);
        p1.setFiscalSerial("AEG0000301");
        p1.setStatus(PrinterStatus.SIN_ASIGNAR);
        when(repository.findById(301L)).thenReturn(Optional.of(p1));
        when(repository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

        FacturaComercialRepository facturaRepo = mock(FacturaComercialRepository.class);
        CommercialInvoiceService invoiceService = mock(CommercialInvoiceService.class);
        PagoComercialRepository pagoRepo = mock(PagoComercialRepository.class);
        FacturaComercial existingPaid = invoiceWithId(77L, "FAC-77", "VENTA", "PAGADO");
        when(facturaRepo.findById(77L)).thenReturn(Optional.of(existingPaid));

        PrinterServiceImpl batchService = adminPrinterService(facturaRepo, invoiceService, pagoRepo);

        assertThatThrownBy(() -> batchService.assignBatch(new PrinterBatchAssignRequest(
                List.of(301L), 5L, null, "PAID", null, null, List.of())))
                .isInstanceOf(AccessDeniedException.class);

        PrinterBatchAssignResponse attached = batchService.assignBatch(new PrinterBatchAssignRequest(
                List.of(301L), 5L, 77L, null, null, null, List.of()));

        assertThat(attached.createdNewOrder()).isFalse();
        assertThat(attached.orderId()).isEqualTo(77L);
        assertThat(p1.getStatus()).isEqualTo(PrinterStatus.ASIGNADA);
        assertThat(p1.getPaid()).isTrue();
        verify(invoiceService, never()).createEntity(any());
    }

    @Test
    void stopEnajenacion_clearsPendingTicketAndCancelsActiveSessionForDistributor() {
        EnajenacionMqttOrchestrator orchestrator = mock(EnajenacionMqttOrchestrator.class);
        PrinterServiceImpl svc = serviceWithOrchestrator(orchestrator);

        var client = new com.aeg.core.client.Client();
        client.setId(44L);
        printer.setStatus(PrinterStatus.ASIGNADA);
        printer.setPaid(true);
        printer.setMacAddress("20:6E:F1:88:4C:68");
        printer.setClient(client);
        printer.setHeader(new PrinterTicketSection(List.of("LINEA 1")));
        printer.setTrailer(new PrinterTicketSection(List.of("GRACIAS")));
        printer.setInstallationDate(java.time.OffsetDateTime.now());

        when(orchestrator.hasActiveSession(1L, "20:6E:F1:88:4C:68")).thenReturn(true);

        PrinterResponse response = svc.stopEnajenacion(1L);

        assertThat(response.status()).isEqualTo(PrinterStatus.ASIGNADA);
        assertThat(response.paid()).isTrue();
        assertThat(response.clientId()).isNull();
        assertThat(response.header()).isNull();
        assertThat(response.trailer()).isNull();
        assertThat(response.installationDate()).isNull();
        assertThat(response.hasTicketConfig()).isFalse();
        verify(orchestrator).cancelActiveSession(
                1L,
                "20:6E:F1:88:4C:68",
                "Enajenación detenida manualmente desde el panel.");
    }

    @Test
    void stopEnajenacion_revertsEnajenadaPrinterToAsignadaForAdmin() {
        when(securityScope.currentUser()).thenReturn(adminUser());
        EnajenacionMqttOrchestrator orchestrator = mock(EnajenacionMqttOrchestrator.class);
        PrinterServiceImpl svc = serviceWithOrchestrator(orchestrator);

        var client = new com.aeg.core.client.Client();
        client.setId(44L);
        printer.setStatus(PrinterStatus.ENAJENADA);
        printer.setPaid(true);
        printer.setClient(client);
        printer.setHeader(new PrinterTicketSection(List.of("LINEA 1")));
        printer.setTrailer(new PrinterTicketSection(List.of("GRACIAS")));
        printer.setInstallationDate(java.time.OffsetDateTime.now());
        printer.setEnajenacionAutorizada(true);
        printer.setCreditInstallments(3);

        PrinterResponse response = svc.stopEnajenacion(1L);

        assertThat(response.status()).isEqualTo(PrinterStatus.ASIGNADA);
        assertThat(response.paid()).isTrue();
        assertThat(response.clientId()).isNull();
        assertThat(response.header()).isNull();
        assertThat(response.trailer()).isNull();
        assertThat(response.installationDate()).isNull();
        assertThat(printer.getEnajenacionAutorizada()).isFalse();
        assertThat(printer.getCreditInstallments()).isNull();
    }

    @Test
    void stopEnajenacion_rejectsDistributorRevertingAlreadyDisposedPrinter() {
        printer.setStatus(PrinterStatus.ENAJENADA);
        assertThatThrownBy(() -> service.stopEnajenacion(1L))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Solo un administrador o soporte");
        verify(repository, never()).save(any());
    }

    @Test
    void stopEnajenacion_returnsUnpaidConsignmentToEnConsignacion() throws Exception {
        when(securityScope.currentUser()).thenReturn(adminUser());
        FacturaComercial unpaid = invoiceWithId(88L, "FAC-88", "CONSIGNACION", "POR_FACTURAR");
        printer.setStatus(PrinterStatus.A_CREDITO);
        printer.setPaid(false);
        printer.setFacturaComercial(unpaid);
        printer.setHeader(new PrinterTicketSection(List.of("LINEA 1")));

        PrinterResponse response = service.stopEnajenacion(1L);

        assertThat(response.status()).isEqualTo(PrinterStatus.EN_CONSIGNACION);
        assertThat(response.paid()).isFalse();
        assertThat(response.clientId()).isNull();
        assertThat(response.header()).isNull();
        assertThat(printer.getFacturaComercial()).isSameAs(unpaid);
    }

    @Test
    void stopEnajenacion_throwsWhenNoEnajenacionPendingOrActive() {
        printer.setStatus(PrinterStatus.ASIGNADA);
        printer.setClient(null);
        printer.setHeader(null);
        printer.setTrailer(null);
        printer.setInstallationDate(null);

        assertThatThrownBy(() -> service.stopEnajenacion(1L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no tiene una enajenación activa o pendiente");
        verify(repository, never()).save(any());
    }

    private PrinterServiceImpl serviceWithOrchestrator(EnajenacionMqttOrchestrator orchestrator) {
        return new PrinterServiceImpl(
                repository,
                modelRepository,
                softwareRepository,
                firmwareRepository,
                distributorRepository,
                clientRepository,
                sealRepository,
                annualInspectionRepository,
                technicalServiceVisitRepository,
                securityScope,
                organizationCapability,
                null,
                null,
                null,
                null,
                null,
                null,
                orchestrator);
    }

    private PrinterServiceImpl adminPrinterService(
            FacturaComercialRepository facturaRepo,
            CommercialInvoiceService invoiceService,
            PagoComercialRepository pagoRepo) {
        return new PrinterServiceImpl(
                repository,
                modelRepository,
                softwareRepository,
                firmwareRepository,
                distributorRepository,
                clientRepository,
                sealRepository,
                annualInspectionRepository,
                technicalServiceVisitRepository,
                securityScope,
                organizationCapability,
                null,
                null,
                null,
                facturaRepo,
                invoiceService,
                pagoRepo);
    }

    private static User adminUser() {
        User admin = new User();
        admin.setId(1L);
        admin.setName("Admin");
        admin.setRole(Role.ADMIN);
        return admin;
    }

    private static FacturaComercial invoiceWithId(
            Long id,
            String numeroFactura,
            String modalidad,
            String estadoCobro) throws Exception {
        Company company = new Company();
        company.setId(7L);
        company.setBusinessName("Demo C.A.");
        FacturaComercial invoice = new FacturaComercial();
        var idField = FacturaComercial.class.getDeclaredField("id");
        idField.setAccessible(true);
        idField.set(invoice, id);
        invoice.setCompany(company);
        invoice.setNumeroFactura(numeroFactura);
        invoice.setModalidad(modalidad);
        invoice.setEstadoCobro(estadoCobro);
        return invoice;
    }
}
