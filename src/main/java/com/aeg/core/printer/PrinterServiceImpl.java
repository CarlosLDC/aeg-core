package com.aeg.core.printer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aeg.core.modificationrequest.ModificationRequestRepository;
import com.aeg.core.modificationrequest.ModificationRequestStatus;
import com.aeg.core.modificationrequest.ModificationTargetType;
import com.aeg.core.printer.credit.PrinterCreditPaymentRepository;

import com.aeg.core.commercial.dto.CommercialInvoiceRequest;
import com.aeg.core.printer.dto.AssignableOrderOptionResponse;
import com.aeg.core.printer.dto.AssignmentPaymentRequest;
import com.aeg.core.printer.dto.PrinterBatchAssignRequest;
import com.aeg.core.printer.dto.PrinterBatchAssignResponse;
import com.aeg.core.printer.dto.PrinterDeleteImpactResponse;
import com.aeg.core.printer.dto.PrinterDependencyRef;
import com.aeg.core.printer.dto.PrinterDispositionRequest;
import com.aeg.core.printer.dto.PrinterEnajenacionAuthorizeRequest;
import com.aeg.core.printer.dto.PrinterEnajenacionTicketResponse;
import com.aeg.core.printer.dto.PrinterRequest;
import com.aeg.core.printer.dto.PrinterResponse;
import com.aeg.core.security.Role;
import com.aeg.core.security.SecurityScopeService;
import com.aeg.core.security.User;
import com.aeg.core.servicecenter.ResourceNotFoundException;
import com.aeg.core.branch.Branch;
import com.aeg.core.client.Client;
import com.aeg.core.commercial.CommercialInvoiceService;
import com.aeg.core.commercial.FacturaComercial;
import com.aeg.core.commercial.FacturaComercialRepository;
import com.aeg.core.commercial.PagoComercial;
import com.aeg.core.commercial.PagoComercialRepository;
import com.aeg.core.company.Company;
import com.aeg.core.enajenacion.mqtt.EnajenacionMqttOrchestrator;
import com.aeg.core.enajenacion.mqtt.EnajenacionTicketExtractor;
import com.aeg.core.enajenacion.mqtt.MacAddressNormalizer;
import com.aeg.core.inspection.AnnualInspection;
import com.aeg.core.inspection.AnnualInspectionRepository;
import com.aeg.core.organization.OrgCapability;
import com.aeg.core.organization.OrganizationCapabilityService;
import com.aeg.core.seal.Seal;
import com.aeg.core.seal.SealRepository;
import com.aeg.core.seal.SealStatus;
import com.aeg.core.technicalservice.TechnicalServiceVisit;
import com.aeg.core.technicalservice.TechnicalServiceVisitRepository;

@Service
@Transactional
public class PrinterServiceImpl implements PrinterService {

    private final PrinterRepository repository;
    private final com.aeg.core.printermodel.PrinterModelRepository modelRepository;
    private final com.aeg.core.software.SoftwareRepository softwareRepository;
    private final com.aeg.core.firmware.FirmwareRepository firmwareRepository;
    private final com.aeg.core.distributor.DistributorRepository distributorRepository;
    private final com.aeg.core.client.ClientRepository clientRepository;
    private final SealRepository sealRepository;
    private final AnnualInspectionRepository annualInspectionRepository;
    private final TechnicalServiceVisitRepository technicalServiceVisitRepository;
    private final SecurityScopeService securityScope;
    private final OrganizationCapabilityService organizationCapability;
    private final ModificationRequestRepository modificationRequestRepository;
    private final PrinterCreditPaymentRepository creditPaymentRepository;
    private final com.aeg.core.inventorybox.InventoryBoxRepository inventoryBoxRepository;
    private final FacturaComercialRepository facturaComercialRepository;
    private final CommercialInvoiceService commercialInvoiceService;
    private final PagoComercialRepository pagoComercialRepository;
    private final EnajenacionMqttOrchestrator enajenacionMqttOrchestrator;
    /**
     * Si es true, el listado omite header/trailer (JSON pesado) y expone solo hasTicketConfig.
     * Poner printers.list.slim-ticket=false para revertir sin tocar código.
     */
    @org.springframework.beans.factory.annotation.Value("${printers.list.slim-ticket:true}")
    private boolean slimTicketInList;

    public PrinterServiceImpl(PrinterRepository repository,
                              com.aeg.core.printermodel.PrinterModelRepository modelRepository,
                              com.aeg.core.software.SoftwareRepository softwareRepository,
                              com.aeg.core.firmware.FirmwareRepository firmwareRepository,
                              com.aeg.core.distributor.DistributorRepository distributorRepository,
                              com.aeg.core.client.ClientRepository clientRepository,
                              SealRepository sealRepository,
                              AnnualInspectionRepository annualInspectionRepository,
                              TechnicalServiceVisitRepository technicalServiceVisitRepository,
                              SecurityScopeService securityScope,
                              OrganizationCapabilityService organizationCapability) {
        this(repository, modelRepository, softwareRepository, firmwareRepository, distributorRepository,
                clientRepository, sealRepository, annualInspectionRepository, technicalServiceVisitRepository,
                securityScope, organizationCapability, null, null, null, null, null, null, null);
    }

    public PrinterServiceImpl(PrinterRepository repository,
                              com.aeg.core.printermodel.PrinterModelRepository modelRepository,
                              com.aeg.core.software.SoftwareRepository softwareRepository,
                              com.aeg.core.firmware.FirmwareRepository firmwareRepository,
                              com.aeg.core.distributor.DistributorRepository distributorRepository,
                              com.aeg.core.client.ClientRepository clientRepository,
                              SealRepository sealRepository,
                              AnnualInspectionRepository annualInspectionRepository,
                              TechnicalServiceVisitRepository technicalServiceVisitRepository,
                              SecurityScopeService securityScope,
                              OrganizationCapabilityService organizationCapability,
                              ModificationRequestRepository modificationRequestRepository,
                              PrinterCreditPaymentRepository creditPaymentRepository) {
        this(repository, modelRepository, softwareRepository, firmwareRepository, distributorRepository,
                clientRepository, sealRepository, annualInspectionRepository, technicalServiceVisitRepository,
                securityScope, organizationCapability, modificationRequestRepository, creditPaymentRepository,
                null, null, null, null, null);
    }

    public PrinterServiceImpl(PrinterRepository repository,
                              com.aeg.core.printermodel.PrinterModelRepository modelRepository,
                              com.aeg.core.software.SoftwareRepository softwareRepository,
                              com.aeg.core.firmware.FirmwareRepository firmwareRepository,
                              com.aeg.core.distributor.DistributorRepository distributorRepository,
                              com.aeg.core.client.ClientRepository clientRepository,
                              SealRepository sealRepository,
                              AnnualInspectionRepository annualInspectionRepository,
                              TechnicalServiceVisitRepository technicalServiceVisitRepository,
                              SecurityScopeService securityScope,
                              OrganizationCapabilityService organizationCapability,
                              ModificationRequestRepository modificationRequestRepository,
                              PrinterCreditPaymentRepository creditPaymentRepository,
                              com.aeg.core.inventorybox.InventoryBoxRepository inventoryBoxRepository) {
        this(repository, modelRepository, softwareRepository, firmwareRepository, distributorRepository,
                clientRepository, sealRepository, annualInspectionRepository, technicalServiceVisitRepository,
                securityScope, organizationCapability, modificationRequestRepository, creditPaymentRepository,
                inventoryBoxRepository, null, null, null, null);
    }

    public PrinterServiceImpl(PrinterRepository repository,
                              com.aeg.core.printermodel.PrinterModelRepository modelRepository,
                              com.aeg.core.software.SoftwareRepository softwareRepository,
                              com.aeg.core.firmware.FirmwareRepository firmwareRepository,
                              com.aeg.core.distributor.DistributorRepository distributorRepository,
                              com.aeg.core.client.ClientRepository clientRepository,
                              SealRepository sealRepository,
                              AnnualInspectionRepository annualInspectionRepository,
                              TechnicalServiceVisitRepository technicalServiceVisitRepository,
                              SecurityScopeService securityScope,
                              OrganizationCapabilityService organizationCapability,
                              ModificationRequestRepository modificationRequestRepository,
                              PrinterCreditPaymentRepository creditPaymentRepository,
                              com.aeg.core.inventorybox.InventoryBoxRepository inventoryBoxRepository,
                              FacturaComercialRepository facturaComercialRepository,
                              CommercialInvoiceService commercialInvoiceService,
                              PagoComercialRepository pagoComercialRepository) {
        this(repository, modelRepository, softwareRepository, firmwareRepository, distributorRepository,
                clientRepository, sealRepository, annualInspectionRepository, technicalServiceVisitRepository,
                securityScope, organizationCapability, modificationRequestRepository, creditPaymentRepository,
                inventoryBoxRepository, facturaComercialRepository, commercialInvoiceService,
                pagoComercialRepository, null);
    }

    @Autowired
    public PrinterServiceImpl(PrinterRepository repository,
                              com.aeg.core.printermodel.PrinterModelRepository modelRepository,
                              com.aeg.core.software.SoftwareRepository softwareRepository,
                              com.aeg.core.firmware.FirmwareRepository firmwareRepository,
                              com.aeg.core.distributor.DistributorRepository distributorRepository,
                              com.aeg.core.client.ClientRepository clientRepository,
                              SealRepository sealRepository,
                              AnnualInspectionRepository annualInspectionRepository,
                              TechnicalServiceVisitRepository technicalServiceVisitRepository,
                              SecurityScopeService securityScope,
                              OrganizationCapabilityService organizationCapability,
                              ModificationRequestRepository modificationRequestRepository,
                              PrinterCreditPaymentRepository creditPaymentRepository,
                              com.aeg.core.inventorybox.InventoryBoxRepository inventoryBoxRepository,
                              FacturaComercialRepository facturaComercialRepository,
                              CommercialInvoiceService commercialInvoiceService,
                              PagoComercialRepository pagoComercialRepository,
                              EnajenacionMqttOrchestrator enajenacionMqttOrchestrator) {
        this.repository = repository;
        this.modelRepository = modelRepository;
        this.softwareRepository = softwareRepository;
        this.firmwareRepository = firmwareRepository;
        this.distributorRepository = distributorRepository;
        this.clientRepository = clientRepository;
        this.sealRepository = sealRepository;
        this.annualInspectionRepository = annualInspectionRepository;
        this.technicalServiceVisitRepository = technicalServiceVisitRepository;
        this.securityScope = securityScope;
        this.organizationCapability = organizationCapability;
        this.modificationRequestRepository = modificationRequestRepository;
        this.creditPaymentRepository = creditPaymentRepository;
        this.inventoryBoxRepository = inventoryBoxRepository;
        this.facturaComercialRepository = facturaComercialRepository;
        this.commercialInvoiceService = commercialInvoiceService;
        this.pagoComercialRepository = pagoComercialRepository;
        this.enajenacionMqttOrchestrator = enajenacionMqttOrchestrator;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PrinterResponse> findAll() {
        List<Printer> printers = securityScope.findVisiblePrinters();
        if (printers.isEmpty()) {
            return List.of();
        }
        Map<Long, Long> pendingRequestsByPrinter = loadPendingEnajenacionRequestMap();
        Map<Long, Integer> boxNumbersById = loadBoxNumberMap();
        Map<Long, CommercialInvoiceRef> invoiceRefsByPrinter = loadCommercialInvoiceRefMap();
        Map<Long, CreditTotals> creditTotalsByPrinter = loadCreditTotalsMap(printers, invoiceRefsByPrinter);
        return printers.stream()
                .map(p -> toResponse(
                        p,
                        !slimTicketInList,
                        pendingRequestsByPrinter.get(p.getId()),
                        creditTotalsByPrinter.get(p.getId()),
                        resolveBoxNumber(p, boxNumbersById),
                        invoiceRefsByPrinter.get(p.getId())))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PrinterResponse findById(Long id) {
        Printer printer = findEntityById(id);
        securityScope.assertPrinterInScope(printer);
        return toResponse(printer);
    }

    @Override
    public PrinterResponse create(PrinterRequest request) {
        if (repository.existsByFiscalSerialIgnoreCase(request.fiscalSerial())) {
            throw new IllegalArgumentException("fiscalSerial already exists: " + request.fiscalSerial());
        }
        String normalizedMac = normalizeMacOrNull(request.macAddress());
        assertMacAvailable(normalizedMac, null);
        Printer p = new Printer();
        if (request.modelId() != null) {
            p.setModel(modelRepository.findById(request.modelId())
                .orElseThrow(() -> new ResourceNotFoundException("Printer model not found with id: " + request.modelId())));
        }
        if (request.softwareId() != null) {
            p.setSoftware(softwareRepository.findById(request.softwareId())
                .orElseThrow(() -> new ResourceNotFoundException("Software not found with id: " + request.softwareId())));
        }
        assertPrinterAssignmentAllowed(p, null, request.distributorId());
        applyDistributor(p, resolveDistributorIdForWrite(request.distributorId()));
        if (request.clientId() != null) {
            var client = clientRepository.findById(request.clientId())
                .orElseThrow(() -> new ResourceNotFoundException("Client not found with id: " + request.clientId()));
            securityScope.assertClientInScope(client);
            p.setClient(client);
        } else {
            p.setClient(null);
        }
        String normalizedSerial = normalizeFiscalSerialForModel(request.fiscalSerial(), p.getModel());
        p.setFiscalSerial(normalizedSerial);
        p.setFinalSalePrice(request.finalSalePrice());
        p.setPaid(request.paid());
        p.setInstallationDate(request.installationDate());
        p.setFirmware(resolveFirmware(request.firmwareId(), request.versionFirmware(), request.modelId()));
        p.setMacAddress(normalizedMac);
        p.setStatus(request.status());
        p.setCreationBatchId(request.creationBatchId());
        applyBox(p, request.boxId());
        if (request.facturaComercialId() != null
                && request.status() != PrinterStatus.SIN_ASIGNAR
                && request.status() != PrinterStatus.DE_FABRICA) {
            applyCommercialInvoiceForRequest(p, request.facturaComercialId());
        }
        String encryptionKey = request.encryptionKey();
        if ((encryptionKey == null || encryptionKey.isBlank()) && normalizedMac != null && request.fiscalSerial() != null) {
            encryptionKey = PrinterEncryptionKeyGenerator.generateKey(request.fiscalSerial(), normalizedMac);
        }
        p.setEncryptionKey(encryptionKey);
        reconcileDistributorPaymentStatus(p, null, request.paid());
        return toResponse(repository.save(p));
    }

    @Override
    public PrinterResponse update(Long id, PrinterRequest request) {
        Printer p = findEntityById(id);
        securityScope.assertPrinterInScope(p);
        if (Role.isDistributorScoped(currentUser().getRole())) {
            throw new AccessDeniedException("Distributors cannot edit printer records. Use software assignment.");
        }
        if (!p.getFiscalSerial().equalsIgnoreCase(request.fiscalSerial()) && repository.existsByFiscalSerialIgnoreCase(request.fiscalSerial())) {
            throw new IllegalArgumentException("fiscalSerial already exists: " + request.fiscalSerial());
        }
        String normalizedMac = normalizeMacOrNull(request.macAddress());
        assertMacAvailable(normalizedMac, p.getId());
        if (request.modelId() != null) {
            p.setModel(modelRepository.findById(request.modelId())
                .orElseThrow(() -> new ResourceNotFoundException("Printer model not found with id: " + request.modelId())));
        }
        if (request.softwareId() != null) {
            p.setSoftware(softwareRepository.findById(request.softwareId())
                .orElseThrow(() -> new ResourceNotFoundException("Software not found with id: " + request.softwareId())));
        }
        Long resolvedDistributorId = resolveDistributorIdForWrite(request.distributorId());
        Long previousDistributorId = p.getDistributorId();
        PrinterStatus previousStatus = p.getStatus();
        if (request.status() == PrinterStatus.SIN_ASIGNAR
                || request.status() == PrinterStatus.DE_FABRICA
                || resolvedDistributorId == null) {
            applyDistributor(p, null);
        } else {
            assertPrinterAssignmentAllowed(p, previousDistributorId, resolvedDistributorId);
            applyDistributor(p, resolvedDistributorId);
        }
        if (request.clientId() != null && request.status() != PrinterStatus.SIN_ASIGNAR && request.status() != PrinterStatus.DE_FABRICA) {
            var client = clientRepository.findById(request.clientId())
                .orElseThrow(() -> new ResourceNotFoundException("Client not found with id: " + request.clientId()));
            securityScope.assertClientInScope(client);
            p.setClient(client);
        } else {
            p.setClient(null);
        }
        if (request.status() == PrinterStatus.SIN_ASIGNAR
                || request.status() == PrinterStatus.DE_FABRICA) {
            p.setHeader(null);
            p.setTrailer(null);
            p.setInstallationDate(null);
            p.setEnajenacionAutorizada(false);
            p.setEnajenacionAutorizadaAt(null);
            p.setEnajenacionAutorizadaBy(null);
            p.setCreditInstallments(null);
            p.setFacturaComercial(null);
        } else if (!request.status().isDisposed()) {
            if (p.getStatus().isDisposed() || p.getClient() == null) {
                p.setHeader(null);
                p.setTrailer(null);
            }
            p.setInstallationDate(request.installationDate());
            if (request.status() != PrinterStatus.EN_CONSIGNACION) {
                p.setEnajenacionAutorizada(false);
                p.setEnajenacionAutorizadaAt(null);
                p.setEnajenacionAutorizadaBy(null);
            }
        } else if (request.installationDate() != null) {
            p.setInstallationDate(request.installationDate());
        }
        if (request.facturaComercialId() != null
                && request.status() != PrinterStatus.SIN_ASIGNAR
                && request.status() != PrinterStatus.DE_FABRICA) {
            applyCommercialInvoiceForRequest(p, request.facturaComercialId());
        }
        String normalizedSerial = normalizeFiscalSerialForModel(request.fiscalSerial(), p.getModel());
        p.setFiscalSerial(normalizedSerial);
        p.setFinalSalePrice(request.finalSalePrice());
        p.setPaid(request.paid());
        p.setFirmware(resolveFirmware(request.firmwareId(), request.versionFirmware(), p.getModelId()));
        boolean macChanged = !java.util.Objects.equals(p.getMacAddress(), normalizedMac);
        p.setMacAddress(normalizedMac);
        p.setStatus(request.status());
        applyBox(p, request.boxId());
        if (request.encryptionKey() != null) {
            p.setEncryptionKey(request.encryptionKey().isBlank() ? null : request.encryptionKey());
        } else if (macChanged || p.getEncryptionKey() == null) {
            if (normalizedMac != null && p.getFiscalSerial() != null) {
                p.setEncryptionKey(PrinterEncryptionKeyGenerator.generateKey(p.getFiscalSerial(), normalizedMac));
            }
        }
        reconcileDistributorPaymentStatus(p, previousStatus, request.paid());
        if (p.getStatus() == PrinterStatus.A_CREDITO
                && p.getFacturaComercial() != null
                && "PAGADO".equalsIgnoreCase(p.getFacturaComercial().getEstadoCobro())) {
            p.setStatus(PrinterStatus.ENAJENADA);
            p.setPaid(true);
        }
        return toResponse(repository.save(p));
    }

    @Override
    public PrinterResponse updateSoftware(Long id, Long softwareId) {
        securityScope.assertCanWriteOperationalData();
        Role actorRole = securityScope.currentUser().getRole();
        if (actorRole != Role.ADMIN && !Role.isDistributorScoped(actorRole)) {
            throw new AccessDeniedException("Not allowed to update printer software");
        }
        Printer p = findEntityById(id);
        securityScope.assertPrinterInScope(p);
        if (softwareId != null) {
            p.setSoftware(softwareRepository.findById(softwareId)
                    .orElseThrow(() -> new ResourceNotFoundException("Software not found with id: " + softwareId)));
        } else {
            p.setSoftware(null);
        }
        return toResponse(repository.save(p));
    }

    @Override
    public PrinterResponse dispose(Long id, PrinterDispositionRequest request) {
        Printer p = findEntityById(id);
        securityScope.assertPrinterInScope(p);
        organizationCapability.assertActorCan(OrgCapability.ENAJENAR);
        return toResponse(applyDisposition(p, request));
    }

    @Override
    public PrinterResponse stopEnajenacion(Long id) {
        Printer p = findEntityById(id);
        securityScope.assertPrinterInScope(p);
        organizationCapability.assertActorCan(OrgCapability.ENAJENAR);

        User actor = currentUser();
        boolean hasActiveSession = enajenacionMqttOrchestrator != null
                && enajenacionMqttOrchestrator.hasActiveSession(p.getId(), p.getMacAddress());
        boolean hasPendingConfig = p.getClient() != null
                || p.getHeader() != null
                || p.getTrailer() != null
                || p.getInstallationDate() != null;
        boolean isDisposed = p.getStatus() != null && p.getStatus().isDisposed();

        if (!isDisposed && !hasPendingConfig && !hasActiveSession) {
            throw new IllegalArgumentException(
                    "La impresora no tiene una enajenación activa o pendiente para detener.");
        }

        if (isDisposed && actor.getRole() != Role.ADMIN && actor.getRole() != Role.SUPPORT) {
            throw new AccessDeniedException(
                    "Solo un administrador o soporte puede revertir una impresora ya enajenada.");
        }

        if (enajenacionMqttOrchestrator != null) {
            enajenacionMqttOrchestrator.cancelActiveSession(
                    p.getId(),
                    p.getMacAddress(),
                    "Enajenación detenida manualmente desde el panel.");
        }

        PrinterStatus targetStatus = resolveStopEnajenacionTargetStatus(p);
        p.setStatus(targetStatus);
        p.setPaid(targetStatus == PrinterStatus.ASIGNADA);
        p.setClient(null);
        p.setHeader(null);
        p.setTrailer(null);
        p.setInstallationDate(null);
        if (targetStatus == PrinterStatus.ASIGNADA) {
            p.setEnajenacionAutorizada(false);
            p.setEnajenacionAutorizadaAt(null);
            p.setEnajenacionAutorizadaBy(null);
            p.setCreditInstallments(null);
        }

        return toResponse(repository.save(p));
    }

    private static PrinterStatus resolveStopEnajenacionTargetStatus(Printer p) {
        PrinterStatus current = p.getStatus();
        if (current == PrinterStatus.EN_CONSIGNACION || current == PrinterStatus.A_CREDITO) {
            boolean invoicePaid = p.getFacturaComercial() != null
                    && "PAGADO".equalsIgnoreCase(p.getFacturaComercial().getEstadoCobro());
            return invoicePaid ? PrinterStatus.ASIGNADA : PrinterStatus.EN_CONSIGNACION;
        }
        if (current == PrinterStatus.LABORATORIO) {
            return (p.getDistributor() != null && Boolean.TRUE.equals(p.getPaid()))
                    ? PrinterStatus.ASIGNADA
                    : PrinterStatus.LABORATORIO;
        }
        if (current == PrinterStatus.SIN_ASIGNAR
                || current == PrinterStatus.DE_FABRICA
                || current == PrinterStatus.DESINCORPORADA) {
            return current;
        }
        return PrinterStatus.ASIGNADA;
    }

    @Override
    @Transactional(readOnly = true)
    public PrinterEnajenacionTicketResponse previewEnajenacionTicket(Long printerId, Long clientId) {
        if (clientId == null) {
            throw new IllegalArgumentException("clientId is required");
        }
        Printer printer = findEntityById(printerId);
        securityScope.assertPrinterInScope(printer);
        organizationCapability.assertActorCan(OrgCapability.ENAJENAR);
        Client client = clientRepository.findById(clientId)
                .orElseThrow(() -> new ResourceNotFoundException("Client not found with id: " + clientId));
        securityScope.assertClientInScope(client);
        Branch branch = client.getBranch();
        if (branch == null) {
            throw new IllegalArgumentException("Client branch is missing");
        }
        Company company = branch.getCompany();
        if (company == null) {
            throw new IllegalArgumentException("Client company is missing");
        }
        if (branch.getAddress() == null || branch.getAddress().isBlank()
                || branch.getCity() == null || branch.getCity().isBlank()
                || branch.getState() == null || branch.getState().isBlank()) {
            throw new IllegalArgumentException("Branch address, city and state are required");
        }
        return new PrinterEnajenacionTicketResponse(
                EnajenacionTicketExtractor.buildDefaultHeader(branch, company),
                EnajenacionTicketExtractor.buildDefaultTrailer());
    }

    @Override
    @Transactional(readOnly = true)
    public PrinterDeleteImpactResponse deleteImpact(Long id) {
        Printer p = findEntityById(id);
        securityScope.assertPrinterInScope(p);
        List<PrinterDependencyRef> dependencies = collectDeleteDependencies(p);
        List<String> consequences = buildDeleteConsequences(dependencies);
        return new PrinterDeleteImpactResponse(
                p.getId(),
                p.getFiscalSerial(),
                dependencies,
                consequences,
                hasBlockingDependencies(dependencies));
    }

    @Override
    public void delete(Long id, boolean force) {
        Printer p = findEntityById(id);
        securityScope.assertPrinterInScope(p);
        List<PrinterDependencyRef> dependencies = collectDeleteDependencies(p);
        boolean blocked = hasBlockingDependencies(dependencies);
        if (blocked && !force) {
            throw new PrinterDeleteBlockedException(
                    "Esta impresora tiene registros vinculados. "
                            + "Puedes forzar la eliminación si aceptas las consecuencias listadas.",
                    dependencies,
                    buildDeleteConsequences(dependencies));
        }
        if (force && blocked) {
            detachAndRemoveDependencies(p.getId());
        }
        repository.delete(p);
    }

    private static boolean hasBlockingDependencies(List<PrinterDependencyRef> dependencies) {
        return dependencies.stream()
                .anyMatch(d -> !"client".equals(d.type()) && !"commercialInvoice".equals(d.type()));
    }

    private void detachAndRemoveDependencies(Long printerId) {
        List<TechnicalServiceVisit> visits =
                technicalServiceVisitRepository.findByPrinter_IdOrderByCreatedAtAsc(printerId);
        for (TechnicalServiceVisit visit : visits) {
            visit.setInstalledSeal(null);
            visit.setRemovedSeal(null);
        }
        if (!visits.isEmpty()) {
            technicalServiceVisitRepository.saveAll(visits);
            technicalServiceVisitRepository.deleteAll(visits);
        }

        List<AnnualInspection> inspections =
                annualInspectionRepository.findByPrinter_IdOrderByCreatedAtAsc(printerId);
        if (!inspections.isEmpty()) {
            annualInspectionRepository.deleteAll(inspections);
        }

        List<Seal> seals = sealRepository.findByPrinter_Id(printerId);
        for (Seal seal : seals) {
            seal.setPrinter(null);
            seal.setInstallationDate(null);
            seal.setRemovalDate(null);
            seal.setStatus(SealStatus.DISPONIBLE);
        }
        if (!seals.isEmpty()) {
            sealRepository.saveAll(seals);
        }
    }

    private List<PrinterDependencyRef> collectDeleteDependencies(Printer printer) {
        Long printerId = printer.getId();
        List<PrinterDependencyRef> deps = new ArrayList<>();

        if (printer.getClient() != null && printer.getClient().getId() != null) {
            Client client = printer.getClient();
            deps.add(new PrinterDependencyRef(
                    "client",
                    client.getId(),
                    "Cliente #" + client.getId() + " (no se elimina; solo se desvincula)"));
        }

        if (printer.getFacturaComercial() != null && printer.getFacturaComercial().getId() != null) {
            FacturaComercial fc = printer.getFacturaComercial();
            String label = fc.getNumeroFactura() != null && !fc.getNumeroFactura().isBlank()
                    ? fc.getNumeroFactura().trim()
                    : "#" + fc.getId();
            deps.add(new PrinterDependencyRef(
                    "commercialInvoice",
                    fc.getId(),
                    "Factura comercial " + label + " (no se elimina; solo se desvincula)"));
        }

        for (Seal seal : sealRepository.findByPrinter_Id(printerId)) {
            deps.add(new PrinterDependencyRef(
                    "seal",
                    seal.getId(),
                    "Precinto " + seal.getSerial() + " (se desvincula y vuelve a disponible)"));
        }
        for (TechnicalServiceVisit visit : technicalServiceVisitRepository.findByPrinter_IdOrderByCreatedAtAsc(printerId)) {
            deps.add(new PrinterDependencyRef(
                    "technicalService",
                    visit.getId(),
                    "Servicio técnico #" + visit.getId() + " (se elimina)"));
        }
        for (AnnualInspection inspection : annualInspectionRepository.findByPrinter_IdOrderByCreatedAtAsc(printerId)) {
            String dateLabel = inspection.getInspectionDate() != null
                    ? inspection.getInspectionDate().toString()
                    : String.valueOf(inspection.getId());
            deps.add(new PrinterDependencyRef(
                    "annualInspection",
                    inspection.getId(),
                    "Inspección anual " + dateLabel + " (se elimina)"));
        }
        return deps;
    }

    private static List<String> buildDeleteConsequences(List<PrinterDependencyRef> dependencies) {
        List<String> consequences = new ArrayList<>();
        boolean hasClient = dependencies.stream().anyMatch(d -> "client".equals(d.type()));
        boolean hasCommercialInvoice = dependencies.stream().anyMatch(d -> "commercialInvoice".equals(d.type()));
        boolean hasSeal = dependencies.stream().anyMatch(d -> "seal".equals(d.type()));
        boolean hasService = dependencies.stream().anyMatch(d -> "technicalService".equals(d.type()));
        boolean hasInspection = dependencies.stream().anyMatch(d -> "annualInspection".equals(d.type()));

        consequences.add("La impresora desaparecerá del catálogo y de Tools/Remoto.");
        if (hasClient) {
            consequences.add("El cliente vinculado NO se eliminará; solo perderá esta impresora.");
        }
        if (hasCommercialInvoice) {
            consequences.add("La factura comercial vinculada NO se eliminará; solo se desvinculará esta impresora.");
        }
        if (hasSeal) {
            consequences.add("Los precintos instalados se desvincularán y quedarán disponibles.");
        }
        if (hasService) {
            consequences.add("Los servicios técnicos de esta impresora se borrarán de forma permanente.");
        }
        if (hasInspection) {
            consequences.add("Las inspecciones anuales de esta impresora se borrarán de forma permanente.");
        }
        if (!hasClient && !hasCommercialInvoice && !hasSeal && !hasService && !hasInspection) {
            consequences.add("No hay registros vinculados adicionales.");
        }
        return consequences;
    }

    private void assertMacAvailable(String normalizedColonMac, Long excludePrinterId) {
        if (normalizedColonMac == null) {
            return;
        }
        String compactMac = MacAddressNormalizer.requireCompactForm(normalizedColonMac);
        if (repository.existsByMacAddressCompactExcludingId(compactMac, excludePrinterId)) {
            throw new IllegalArgumentException("macAddress already exists: " + normalizedColonMac);
        }
    }

    private static String normalizeMacOrNull(String macAddress) {
        if (macAddress == null || macAddress.isBlank()) {
            return null;
        }
        return MacAddressNormalizer.toColonForm(macAddress.trim());
    }

    private Printer findEntityById(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Printer not found with id: " + id));
    }

    private User currentUser() {
        return securityScope.currentUser();
    }

    private Long resolveDistributorIdForWrite(Long requestedDistributorId) {
        User user = currentUser();
        if (!Role.isDistributorScoped(user.getRole())) {
            return requestedDistributorId;
        }
        Long ownDistributorId = user.getDistributorId();
        if (ownDistributorId == null) {
            throw new AccessDeniedException("Distributor user has no distributor assignment");
        }
        if (requestedDistributorId != null && !requestedDistributorId.equals(ownDistributorId)) {
            throw new AccessDeniedException("Cannot assign printer to another distributor");
        }
        return ownDistributorId;
    }

    private void applyDistributor(Printer printer, Long distributorId) {
        if (distributorId != null) {
            printer.setDistributor(distributorRepository.findById(distributorId)
                .orElseThrow(() -> new ResourceNotFoundException("Distributor not found with id: " + distributorId)));
        } else if (!Role.isDistributorScoped(currentUser().getRole())) {
            printer.setDistributor(null);
        }
    }

    /**
     * Distribuidor: única mutación permitida — enajenar impresora asignada a un cliente propio.
     */
    private Printer applyDistributorDisposition(Printer printer, PrinterRequest request) {
        if (request.status() == PrinterStatus.ENAJENADA) {
            throw new IllegalArgumentException(
                    "Use POST /api/printers/{id}/enajenar with header and trailer to register enajenacion ticket");
        }
        throw new AccessDeniedException("Distributors can only dispose assigned printers to a client");
    }

    private void assertPrinterAssignmentAllowed(
            Printer printer,
            Long previousDistributorId,
            Long requestedDistributorId) {
        Long resolved = resolveDistributorIdForWrite(requestedDistributorId);
        if (resolved == null) {
            return;
        }
        if (previousDistributorId != null && previousDistributorId.equals(resolved)) {
            return;
        }
        PrinterStatus status = printer.getStatus();
        if (status == PrinterStatus.DE_FABRICA || status == PrinterStatus.SIN_ASIGNAR) {
            organizationCapability.assertActorCan(OrgCapability.ASSIGN_TO_DISTRIBUTOR);
        }
    }

    /**
     * El estatus es la fuente de verdad del ciclo de vida; sincroniza se_pago y mantiene retrocompatibilidad
     * con payloads que aún envían paid explícito al asignar o liquidar consignación.
     */
    private void reconcileDistributorPaymentStatus(
            Printer printer,
            PrinterStatus previousStatus,
            Boolean requestedPaid) {
        PrinterStatus status = printer.getStatus();
        if (printer.getDistributor() != null) {
            if (status == PrinterStatus.ASIGNADA
                    && Boolean.FALSE.equals(requestedPaid)
                    && previousStatus != PrinterStatus.EN_CONSIGNACION) {
                status = PrinterStatus.EN_CONSIGNACION;
                printer.setStatus(status);
            } else if (status == PrinterStatus.EN_CONSIGNACION
                    && Boolean.TRUE.equals(requestedPaid)
                    && previousStatus != PrinterStatus.ASIGNADA) {
                status = PrinterStatus.ASIGNADA;
                printer.setStatus(status);
                printer.setEnajenacionAutorizada(false);
                printer.setEnajenacionAutorizadaAt(null);
                printer.setEnajenacionAutorizadaBy(null);
            } else if (status == PrinterStatus.A_CREDITO
                    && Boolean.TRUE.equals(requestedPaid)
                    && previousStatus != PrinterStatus.ENAJENADA) {
                status = PrinterStatus.ENAJENADA;
                printer.setStatus(status);
            }
        }
        printer.setPaid(status == PrinterStatus.ASIGNADA || status == PrinterStatus.ENAJENADA);
    }

    private Printer applyDisposition(Printer printer, PrinterDispositionRequest request) {
        if (printer.getStatus() != PrinterStatus.ASIGNADA
                && printer.getStatus() != PrinterStatus.EN_CONSIGNACION
                && !printer.getStatus().isDisposed()) {
            throw new IllegalArgumentException(
                    "Only assigned, consignment, or disposed printers can configure disposition ticket");
        }
        if (printer.getStatus() == PrinterStatus.ASIGNADA && !Boolean.TRUE.equals(printer.getPaid())) {
            throw new IllegalArgumentException(
                    "Solo se pueden enajenar impresoras con estatus de pago Pagada.");
        }
        if (printer.getStatus() == PrinterStatus.EN_CONSIGNACION
                && !Boolean.TRUE.equals(printer.getEnajenacionAutorizada())) {
            throw new IllegalArgumentException(
                    "Esta impresora en consignación requiere permiso aprobado del administrador antes de poder enajenarse.");
        }
        if (request.clientId() == null) {
            throw new IllegalArgumentException("clientId is required to dispose a printer");
        }

        var client = clientRepository.findById(request.clientId())
                .orElseThrow(() -> new ResourceNotFoundException("Client not found with id: " + request.clientId()));
        securityScope.assertClientInScope(client);
        var branch = client.getBranch();
        var company = branch != null ? branch.getCompany() : null;
        if (company != null && !com.aeg.core.enajenacion.mqtt.RifFormatter.isValidFiscalRif(company.getRif())) {
            throw new IllegalArgumentException(
                    "El RIF de la empresa (" + company.getRif() + ") debe tener 9 dígitos (ej. J-123456789). Si tiene menos, completa con ceros a la izquierda antes de enajenar.");
        }
        printer.setClient(client);
        printer.setHeader(PrinterTicketValidator.normalizeHeader(request.header()));
        printer.setTrailer(PrinterTicketValidator.normalizeTrailer(request.trailer()));
        if (request.installationDate() != null) {
            printer.setInstallationDate(request.installationDate());
        } else if (printer.getInstallationDate() == null
                || !printer.getStatus().isDisposed()) {
            printer.setInstallationDate(java.time.OffsetDateTime.now());
        }
        return repository.save(printer);
    }

    @Override
    public PrinterResponse authorizeEnajenacion(Long id, PrinterEnajenacionAuthorizeRequest request) {
        User admin = securityScope.currentUser();
        if (admin.getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Solo un administrador puede dar permiso para enajenar una impresora en consignación.");
        }
        Printer printer = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Printer not found with id: " + id));
        if (printer.getStatus() != PrinterStatus.EN_CONSIGNACION) {
            throw new IllegalArgumentException(
                    "Solo se puede dar permiso de enajenación a impresoras en consignación.");
        }
        if (Boolean.TRUE.equals(printer.getEnajenacionAutorizada())) {
            throw new IllegalArgumentException(
                    "Esta impresora ya tiene permiso aprobado para enajenarse.");
        }
        if (request.facturaComercialId() != null && request.newCommercialInvoice() != null) {
            throw new IllegalArgumentException(
                    "Debes seleccionar una factura comercial existente o crear una nueva, no ambas opciones.");
        }
        if (request.facturaComercialId() == null && request.newCommercialInvoice() == null) {
            throw new IllegalArgumentException(
                    "Debes asociar una factura comercial existente o crear una nueva para dar permiso de enajenación.");
        }

        FacturaComercial invoice;
        if (request.facturaComercialId() != null) {
            if (facturaComercialRepository == null) {
                throw new IllegalStateException("FacturaComercialRepository not available");
            }
            invoice = facturaComercialRepository.findById(request.facturaComercialId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Commercial invoice not found with id: " + request.facturaComercialId()));
        } else {
            if (commercialInvoiceService == null) {
                throw new IllegalStateException("CommercialInvoiceService not available");
            }
            invoice = commercialInvoiceService.createEntity(request.newCommercialInvoice());
        }

        java.time.OffsetDateTime now = java.time.OffsetDateTime.now();
        printer.setFacturaComercial(invoice);
        printer.setEnajenacionAutorizada(true);
        printer.setEnajenacionAutorizadaAt(now);
        printer.setEnajenacionAutorizadaBy(admin.getId());
        printer.setCreditInstallments(request.creditInstallments());
        if (request.finalSalePrice() != null) {
            printer.setFinalSalePrice(request.finalSalePrice());
        }
        Printer saved = repository.save(printer);

        if (modificationRequestRepository != null) {
            modificationRequestRepository
                    .findFirstByTargetTypeAndTargetIdAndStatusOrderByCreatedAtDesc(
                            ModificationTargetType.PRINTER_ENAJENACION,
                            printer.getId(),
                            ModificationRequestStatus.PENDING)
                    .ifPresent(req -> {
                        Map<String, Object> data = new java.util.LinkedHashMap<>(
                                req.getProposedData() != null ? req.getProposedData() : Map.of());
                        data.put("approvedInstallments", request.creditInstallments());
                        if (invoice.getId() != null) {
                            data.put("facturaComercialId", invoice.getId());
                        }
                        if (invoice.getNumeroFactura() != null) {
                            data.put("facturaComercialNumero", invoice.getNumeroFactura());
                        }
                        data.put("reviewedAt", now.toString());
                        data.put("reviewedByName", admin.getName());
                        req.setProposedData(data);
                        req.setStatus(ModificationRequestStatus.APPROVED);
                        modificationRequestRepository.save(req);
                    });
        }

        return toResponse(saved);
    }

    private com.aeg.core.firmware.Firmware resolveFirmware(Long firmwareId, String versionFirmware, Long modelId) {
        if (firmwareId != null) {
            return firmwareRepository.findById(firmwareId)
                    .orElseThrow(() -> new ResourceNotFoundException("Firmware not found with id: " + firmwareId));
        }
        if (versionFirmware != null && !versionFirmware.isBlank()) {
            String ver = versionFirmware.trim();
            if (modelId != null) {
                var byModel = firmwareRepository.findFirstByVersionAndPrinterModel_IdOrderByCreatedAtDesc(ver, modelId);
                if (byModel.isPresent()) {
                    return byModel.get();
                }
            }
            var generic = firmwareRepository.findFirstByVersionAndPrinterModelIsNullOrderByCreatedAtDesc(ver);
            if (generic.isPresent()) {
                return generic.get();
            }
            return firmwareRepository.findFirstByVersionOrderByCreatedAtDesc(ver).orElse(null);
        }
        return null;
    }

    private PrinterResponse toResponse(Printer p) {
        Long pendingRequestId = modificationRequestRepository != null && p.getId() != null
                ? modificationRequestRepository
                        .findFirstByTargetTypeAndTargetIdAndStatusOrderByCreatedAtDesc(
                                ModificationTargetType.PRINTER_ENAJENACION,
                                p.getId(),
                                ModificationRequestStatus.PENDING)
                        .map(mr -> mr.getId())
                        .orElse(null)
                : null;
        CommercialInvoiceRef invoiceRef = resolveSingleCommercialInvoiceRef(p);
        CreditTotals totals = resolveSingleCreditTotals(p, invoiceRef);
        return toResponse(
                p,
                true,
                pendingRequestId,
                totals,
                resolveSingleBoxNumber(p),
                invoiceRef);
    }

    private PrinterResponse toResponse(
            Printer p,
            boolean includeTicketBody,
            Long pendingEnajenacionRequestId,
            CreditTotals creditTotals,
            Integer boxNumber,
            CommercialInvoiceRef commercialInvoiceRef) {
        Long invoiceId = commercialInvoiceRef != null ? commercialInvoiceRef.id() : p.getFacturaComercialId();
        String invoiceNumber = commercialInvoiceRef != null ? commercialInvoiceRef.numeroFactura() : null;
        String invoiceModalidad = commercialInvoiceRef != null ? commercialInvoiceRef.modalidad() : null;
        String invoiceEstadoCobro = commercialInvoiceRef != null ? commercialInvoiceRef.estadoCobro() : null;
        return new PrinterResponse(
                p.getId(),
                p.getModelId(),
                p.getSoftwareId(),
                p.getClientId(),
                p.getFiscalSerial(),
                p.getFinalSalePrice(),
                p.getCreatedAt(),
                p.getCreationBatchId(),
                p.getStatus(),
                p.getDistributorId(),
                p.getPaid(),
                p.getInstallationDate(),
                p.getFirmwareId(),
                p.getVersionFirmware(),
                p.getMacAddress(),
                includeTicketBody ? p.getHeader() : null,
                includeTicketBody ? p.getTrailer() : null,
                p.getEncryptionKey(),
                PrinterResponse.ticketConfigured(p.getHeader()),
                p.isFirmwareUpdateUnverified(),
                Boolean.TRUE.equals(p.getEnajenacionAutorizada()),
                p.getEnajenacionAutorizadaAt(),
                p.getCreditInstallments(),
                pendingEnajenacionRequestId,
                creditTotals != null ? creditTotals.totalPaid() : BigDecimal.ZERO,
                creditTotals != null ? creditTotals.paymentCount() : 0L,
                p.getBoxId(),
                boxNumber,
                invoiceId,
                invoiceNumber,
                invoiceModalidad,
                invoiceEstadoCobro
        );
    }

    private static final int MAX_PRINTERS_PER_BOX = 8;

    private static final Set<String> BATCH_PAYMENT_METHODS = Set.of(
            "BNC", "BINANCE", "ZELLE", "DOLARES_EFECTIVO", "BCV", "OTRO");

    @Override
    @Transactional(readOnly = true)
    public List<AssignableOrderOptionResponse> findAssignableOrders(Long distributorId) {
        organizationCapability.assertActorCan(OrgCapability.ASSIGN_TO_DISTRIBUTOR);
        if (distributorId == null || distributorId <= 0) {
            throw new IllegalArgumentException("distributorId is required");
        }
        var distributor = distributorRepository.findById(distributorId)
                .orElseThrow(() -> new ResourceNotFoundException("Distributor not found with id: " + distributorId));
        Branch branch = distributor.getBranch();
        Company company = branch != null ? branch.getCompany() : null;
        if (company == null || company.getId() == null || facturaComercialRepository == null) {
            return List.of();
        }
        List<FacturaComercial> orders = facturaComercialRepository
                .findTop25ByCompany_IdOrderByCreatedAtDesc(company.getId());
        if (orders == null || orders.isEmpty()) {
            return List.of();
        }
        return orders.stream()
                .map(order -> new AssignableOrderOptionResponse(
                        order.getId(),
                        order.getNumeroFactura(),
                        company.getId(),
                        order.getModalidad(),
                        order.getEstadoCobro(),
                        repository.countByFacturaComercial_Id(order.getId()),
                        order.getCreatedAt()))
                .toList();
    }

    @Override
    public PrinterBatchAssignResponse assignBatch(PrinterBatchAssignRequest request) {
        if (request == null || request.printerIds() == null || request.printerIds().isEmpty()) {
            throw new IllegalArgumentException("Debes seleccionar al menos una impresora.");
        }
        if (request.distributorId() == null || request.distributorId() <= 0) {
            throw new IllegalArgumentException("La distribuidora es obligatoria.");
        }
        organizationCapability.assertActorCan(OrgCapability.ASSIGN_TO_DISTRIBUTOR);

        User actor = securityScope.currentUser();
        Role actorRole = actor.getRole();
        boolean canManageFinance = actorRole == Role.ADMIN || actorRole == Role.FINANCE;

        var distributor = distributorRepository.findById(request.distributorId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Distributor not found with id: " + request.distributorId()));
        Branch branch = distributor.getBranch();
        Company company = branch != null ? branch.getCompany() : null;
        if (company == null || company.getId() == null) {
            throw new IllegalArgumentException(
                    "La distribuidora no tiene una empresa asociada para generar o vincular la orden.");
        }

        List<AssignmentPaymentRequest> payments = request.payments() == null
                ? List.of()
                : request.payments();
        boolean hasPayments = !payments.isEmpty();
        if (hasPayments && !canManageFinance) {
            throw new AccessDeniedException(
                    "Solo Administrador o Finanzas pueden registrar pagos al asignar.");
        }

        Set<Long> distinctIds = new LinkedHashSet<>();
        for (Long id : request.printerIds()) {
            if (id == null || id <= 0) {
                throw new IllegalArgumentException("Identificador de impresora inválido.");
            }
            distinctIds.add(id);
        }

        List<Printer> printers = new ArrayList<>(distinctIds.size());
        for (Long id : distinctIds) {
            Printer printer = findEntityById(id);
            securityScope.assertPrinterInScope(printer);
            if (printer.getStatus() != PrinterStatus.SIN_ASIGNAR
                    && printer.getStatus() != PrinterStatus.DE_FABRICA) {
                throw new IllegalArgumentException(
                        "La impresora " + printer.getFiscalSerial() + " ya está asignada o enajenada.");
            }
            if (printer.getDistributor() != null || printer.getClient() != null) {
                throw new IllegalArgumentException(
                        "La impresora " + printer.getFiscalSerial() + " ya tiene distribuidora o cliente asignado.");
            }
            printers.add(printer);
        }

        FacturaComercial order;
        boolean createdNewOrder;
        if (request.existingOrderId() != null) {
            if (facturaComercialRepository == null) {
                throw new IllegalStateException("FacturaComercialRepository not available");
            }
            order = facturaComercialRepository.findById(request.existingOrderId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Commercial invoice not found with id: " + request.existingOrderId()));
            Long orderCompanyId = order.getCompany() != null ? order.getCompany().getId() : null;
            if (orderCompanyId != null && !orderCompanyId.equals(company.getId())) {
                throw new IllegalArgumentException(
                        "La orden seleccionada pertenece a otra empresa.");
            }
            createdNewOrder = false;
        } else {
            if (commercialInvoiceService == null) {
                throw new IllegalStateException("CommercialInvoiceService not available");
            }
            String condition = request.condition() == null
                    ? ""
                    : request.condition().trim().toUpperCase(Locale.ROOT);
            String modalidad;
            String estadoCobro;
            switch (condition) {
                case "PAID" -> {
                    if (!canManageFinance) {
                        throw new AccessDeniedException(
                                "Solo Administrador o Finanzas pueden marcar una orden nueva como pagada al 100 %.");
                    }
                    modalidad = "VENTA";
                    estadoCobro = "PAGADO";
                }
                case "PENDING" -> {
                    modalidad = "VENTA";
                    estadoCobro = hasPayments ? "PAGO_PARCIAL" : "PENDIENTE_PAGO";
                }
                case "CONSIGNMENT" -> {
                    if (hasPayments) {
                        throw new IllegalArgumentException(
                                "Las órdenes en consignación no aceptan pagos al asignar.");
                    }
                    modalidad = "CONSIGNACION";
                    estadoCobro = "POR_FACTURAR";
                }
                default -> throw new IllegalArgumentException(
                        "Condición comercial inválida. Usa PAID, PENDING o CONSIGNMENT.");
            }
            CommercialInvoiceRequest invoiceReq = CommercialInvoiceRequest.builder()
                    .empresaId(company.getId())
                    .numeroFactura(canManageFinance ? trimToNull(request.numeroFactura()) : null)
                    .montoTotal(canManageFinance ? request.montoTotal() : null)
                    .modalidad(modalidad)
                    .estadoCobro(estadoCobro)
                    .build();
            order = commercialInvoiceService.createEntity(invoiceReq);
            createdNewOrder = true;
        }

        boolean fullyPaid = "PAGADO".equalsIgnoreCase(order.getEstadoCobro());
        PrinterStatus targetStatus = fullyPaid ? PrinterStatus.ASIGNADA : PrinterStatus.EN_CONSIGNACION;
        for (Printer printer : printers) {
            printer.setDistributor(distributor);
            printer.setFacturaComercial(order);
            printer.setPaid(fullyPaid);
            printer.setStatus(targetStatus);
        }
        List<Printer> savedPrinters = repository.saveAll(printers);

        int paymentsCreated = 0;
        if (hasPayments) {
            if (pagoComercialRepository == null) {
                throw new IllegalStateException("PagoComercialRepository not available");
            }
            for (AssignmentPaymentRequest draft : payments) {
                pagoComercialRepository.save(toBatchPayment(order, draft, actor));
                paymentsCreated++;
            }
        }

        List<PrinterResponse> responses = savedPrinters.stream()
                .map(this::toResponse)
                .toList();

        return new PrinterBatchAssignResponse(
                order.getId(),
                order.getNumeroFactura(),
                order.getModalidad(),
                order.getEstadoCobro(),
                createdNewOrder,
                responses.size(),
                paymentsCreated,
                responses);
    }

    private PagoComercial toBatchPayment(
            FacturaComercial order,
            AssignmentPaymentRequest draft,
            User registrar) {
        if (draft == null || draft.metodoBanco() == null || draft.metodoBanco().isBlank()) {
            throw new IllegalArgumentException("El método de pago es obligatorio.");
        }
        String method = draft.metodoBanco().trim().toUpperCase(Locale.ROOT);
        if (!BATCH_PAYMENT_METHODS.contains(method)) {
            throw new IllegalArgumentException("Método de pago no válido.");
        }
        if (draft.monto() != null && draft.monto().signum() < 0) {
            throw new IllegalArgumentException("El monto del pago no puede ser negativo.");
        }
        PagoComercial payment = new PagoComercial();
        payment.setFacturaComercial(order);
        payment.setMetodoBanco(method);
        payment.setReferencia(trimToNull(draft.referencia()));
        payment.setMonto(draft.monto());
        payment.setCuentaDestino(trimToNull(draft.cuentaDestino()));
        payment.setFechaPago(draft.fechaPago() != null ? draft.fechaPago() : LocalDate.now());
        payment.setNotas(trimToNull(draft.notas()));
        payment.setRegisteredBy(registrar);
        return payment;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void applyCommercialInvoiceForRequest(Printer printer, Long facturaComercialId) {
        if (facturaComercialId == null) {
            return;
        }
        if (facturaComercialRepository == null) {
            throw new IllegalStateException("FacturaComercialRepository not available");
        }
        FacturaComercial invoice = facturaComercialRepository.findById(facturaComercialId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Commercial invoice not found with id: " + facturaComercialId));
        printer.setFacturaComercial(invoice);
    }

    private void applyBox(Printer printer, Long boxId) {
        if (boxId == null) {
            printer.setBox(null);
            return;
        }
        if (inventoryBoxRepository == null) {
            throw new IllegalStateException("InventoryBoxRepository not available");
        }
        boolean isBoxChange = printer.getBox() == null || !boxId.equals(printer.getBox().getId());
        if (isBoxChange && repository.countByBox_Id(boxId) >= MAX_PRINTERS_PER_BOX) {
            throw new IllegalArgumentException("La caja seleccionada ya tiene el límite máximo de 8 impresoras.");
        }
        printer.setBox(inventoryBoxRepository.findById(boxId)
                .orElseThrow(() -> new ResourceNotFoundException("Inventory box not found with id: " + boxId)));
    }

    private Map<Long, Integer> loadBoxNumberMap() {
        if (inventoryBoxRepository == null) {
            return Map.of();
        }
        List<Object[]> rows = inventoryBoxRepository.findAllIdAndBoxNumbers();
        if (rows == null || rows.isEmpty()) {
            return Map.of();
        }
        Map<Long, Integer> map = new HashMap<>();
        for (Object[] row : rows) {
            if (row != null && row.length >= 2 && row[0] instanceof Number id && row[1] instanceof Number boxNumber) {
                map.put(id.longValue(), boxNumber.intValue());
            }
        }
        return map;
    }

    private Integer resolveBoxNumber(Printer p, Map<Long, Integer> boxNumbersById) {
        Long boxId = p.getBoxId();
        if (boxId == null) {
            return null;
        }
        return boxNumbersById.get(boxId);
    }

    private Integer resolveSingleBoxNumber(Printer p) {
        Long boxId = p.getBoxId();
        if (boxId == null || inventoryBoxRepository == null) {
            return null;
        }
        return inventoryBoxRepository.findById(boxId)
                .map(com.aeg.core.inventorybox.InventoryBox::getBoxNumber)
                .orElse(null);
    }

    private Map<Long, Long> loadPendingEnajenacionRequestMap() {
        if (modificationRequestRepository == null) {
            return Map.of();
        }
        Map<Long, Long> map = new HashMap<>();
        for (Object[] row : modificationRequestRepository
                .findPendingTargetIdsAndRequestIds(ModificationTargetType.PRINTER_ENAJENACION)) {
            if (row != null && row.length >= 2 && row[0] instanceof Number targetId && row[1] instanceof Number reqId) {
                map.putIfAbsent(targetId.longValue(), reqId.longValue());
            }
        }
        return map;
    }

    private Map<Long, CreditTotals> loadCreditTotalsMap(
            List<Printer> printers,
            Map<Long, CommercialInvoiceRef> invoiceRefsByPrinter) {
        if (printers.isEmpty()) {
            return Map.of();
        }
        Map<Long, CreditTotals> map = new HashMap<>();
        List<Long> legacyPrinterIds = new ArrayList<>();
        Map<Long, CreditTotals> invoiceTotalsByInvoiceId = null;

        for (Printer p : printers) {
            if (p.getId() == null) {
                continue;
            }
            CommercialInvoiceRef invoiceRef = invoiceRefsByPrinter.get(p.getId());
            if (invoiceRef != null && invoiceRef.id() != null && pagoComercialRepository != null) {
                if (invoiceTotalsByInvoiceId == null) {
                    invoiceTotalsByInvoiceId = loadCommercialPaymentTotalsByInvoiceId();
                }
                CreditTotals invoiceTotals = invoiceTotalsByInvoiceId.get(invoiceRef.id());
                if (invoiceTotals != null) {
                    map.put(p.getId(), invoiceTotals);
                }
            } else {
                legacyPrinterIds.add(p.getId());
            }
        }

        if (creditPaymentRepository != null && !legacyPrinterIds.isEmpty()) {
            for (Object[] row : creditPaymentRepository.summarizeByPrinterIds(legacyPrinterIds)) {
                if (row != null && row.length >= 3 && row[0] instanceof Number printerId) {
                    long count = row[1] instanceof Number n ? n.longValue() : 0L;
                    BigDecimal total = toBigDecimal(row[2]);
                    map.put(printerId.longValue(), new CreditTotals(count, total));
                }
            }
        }
        return map;
    }

    private CreditTotals resolveSingleCreditTotals(Printer p, CommercialInvoiceRef invoiceRef) {
        if (p == null || p.getId() == null) {
            return null;
        }
        if (invoiceRef != null && invoiceRef.id() != null && pagoComercialRepository != null) {
            List<PagoComercial> payments = pagoComercialRepository.findByFacturaComercial_Id(invoiceRef.id());
            if (payments == null || payments.isEmpty()) {
                return new CreditTotals(0L, BigDecimal.ZERO);
            }
            BigDecimal total = payments.stream()
                    .map(PagoComercial::getMonto)
                    .filter(java.util.Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            return new CreditTotals(payments.size(), total);
        }
        if (creditPaymentRepository == null) {
            return null;
        }
        for (Object[] row : creditPaymentRepository.summarizeByPrinterIds(List.of(p.getId()))) {
            if (row != null && row.length >= 3 && row[0] instanceof Number) {
                long count = row[1] instanceof Number n ? n.longValue() : 0L;
                BigDecimal total = toBigDecimal(row[2]);
                return new CreditTotals(count, total);
            }
        }
        return null;
    }

    private Map<Long, CreditTotals> loadCommercialPaymentTotalsByInvoiceId() {
        List<Object[]> rows = pagoComercialRepository.summarizePaymentsByFacturaComercialId();
        if (rows == null || rows.isEmpty()) {
            return Map.of();
        }
        Map<Long, CreditTotals> totals = new HashMap<>();
        for (Object[] row : rows) {
            if (row != null && row.length >= 3 && row[0] instanceof Number invoiceId) {
                long count = row[1] instanceof Number n ? n.longValue() : 0L;
                BigDecimal total = toBigDecimal(row[2]);
                totals.put(invoiceId.longValue(), new CreditTotals(count, total));
            }
        }
        return totals;
    }

    private static BigDecimal toBigDecimal(Object raw) {
        if (raw instanceof BigDecimal bd) {
            return bd;
        }
        if (raw instanceof Number num) {
            return BigDecimal.valueOf(num.doubleValue());
        }
        return BigDecimal.ZERO;
    }

    private static String normalizeFiscalSerialForModel(
            String rawSerial,
            com.aeg.core.printermodel.PrinterModel model) {
        String normalized = rawSerial == null ? "" : rawSerial.trim().toUpperCase(java.util.Locale.ROOT);
        if (model != null && model.getSerialPrefix() != null && !model.getSerialPrefix().isBlank()) {
            String expectedPrefix = model.getSerialPrefix().trim().toUpperCase(java.util.Locale.ROOT);
            if (!normalized.startsWith(expectedPrefix)) {
                throw new IllegalArgumentException(
                        "fiscalSerial must start with model prefix " + expectedPrefix);
            }
        }
        return normalized;
    }

    private Map<Long, CommercialInvoiceRef> loadCommercialInvoiceRefMap() {
        List<Object[]> rows = repository.findAllPrinterCommercialInvoiceRefs();
        if (rows == null || rows.isEmpty()) {
            return Map.of();
        }
        Map<Long, CommercialInvoiceRef> map = new HashMap<>();
        for (Object[] row : rows) {
            if (row != null && row.length >= 3 && row[0] instanceof Number printerId && row[1] instanceof Number invoiceId) {
                String numeroFactura = row[2] != null ? row[2].toString() : null;
                String modalidad = row.length >= 4 && row[3] != null ? row[3].toString() : null;
                String estadoCobro = row.length >= 5 && row[4] != null ? row[4].toString() : null;
                map.put(printerId.longValue(), new CommercialInvoiceRef(
                        invoiceId.longValue(), numeroFactura, modalidad, estadoCobro));
            }
        }
        return map;
    }

    private CommercialInvoiceRef resolveSingleCommercialInvoiceRef(Printer p) {
        if (p == null) {
            return null;
        }
        if (p.getFacturaComercial() != null) {
            FacturaComercial fc = p.getFacturaComercial();
            return new CommercialInvoiceRef(
                    fc.getId(),
                    fc.getNumeroFactura(),
                    fc.getModalidad(),
                    fc.getEstadoCobro());
        }
        if (p.getId() == null) {
            return null;
        }
        List<Object[]> rows = repository.findPrinterCommercialInvoiceRef(p.getId());
        if (rows == null || rows.isEmpty()) {
            return null;
        }
        Object[] row = rows.get(0);
        if (row != null && row.length >= 2 && row[0] instanceof Number invoiceId) {
            String numeroFactura = row[1] != null ? row[1].toString() : null;
            String modalidad = row.length >= 3 && row[2] != null ? row[2].toString() : null;
            String estadoCobro = row.length >= 4 && row[3] != null ? row[3].toString() : null;
            return new CommercialInvoiceRef(invoiceId.longValue(), numeroFactura, modalidad, estadoCobro);
        }
        return null;
    }

    private record CreditTotals(long paymentCount, BigDecimal totalPaid) {}

    private record CommercialInvoiceRef(Long id, String numeroFactura, String modalidad, String estadoCobro) {}
}
