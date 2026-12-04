package com.aeg.core.commercial;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.aeg.core.branch.Branch;
import com.aeg.core.commercial.dto.CommercialInvoiceCompleteRequest;
import com.aeg.core.commercial.dto.CommercialInvoiceRequest;
import com.aeg.core.commercial.dto.CommercialInvoiceResponse;
import com.aeg.core.company.Company;
import com.aeg.core.company.CompanyRepository;
import com.aeg.core.distributor.Distributor;
import com.aeg.core.distributor.DistributorRepository;
import com.aeg.core.printer.Printer;
import com.aeg.core.printer.PrinterRepository;
import com.aeg.core.printer.PrinterStatus;
import com.aeg.core.servicecenter.ResourceNotFoundException;

@Service
@Transactional
public class CommercialInvoiceServiceImpl implements CommercialInvoiceService {

    private static final Set<String> ALLOWED_MODALIDADES = Set.of(
            "VENTA", "CONSIGNACION", "DONACION_REGALO", "PRESTAMO", "MUESTRA_SENIAT");

    private static final Set<String> ALLOWED_ESTADOS_COBRO = Set.of(
            "PAGADO", "PAGO_PARCIAL", "DEBE_IVA", "PENDIENTE_PAGO", "POR_FACTURAR", "SIN_CARGO");

    private final FacturaComercialRepository facturaRepository;
    private final CompanyRepository companyRepository;
    private final PagoComercialRepository pagoRepository;
    private final PrinterRepository printerRepository;
    private final DistributorRepository distributorRepository;
    private final FacturaEmitidaRepository facturaEmitidaRepository;
    private final GuiaDespachoRepository guiaDespachoRepository;

    public CommercialInvoiceServiceImpl(
            FacturaComercialRepository facturaRepository,
            CompanyRepository companyRepository,
            PagoComercialRepository pagoRepository,
            PrinterRepository printerRepository) {
        this(facturaRepository, companyRepository, pagoRepository, printerRepository, null);
    }

    public CommercialInvoiceServiceImpl(
            FacturaComercialRepository facturaRepository,
            CompanyRepository companyRepository,
            PagoComercialRepository pagoRepository,
            PrinterRepository printerRepository,
            DistributorRepository distributorRepository) {
        this(facturaRepository, companyRepository, pagoRepository, printerRepository, distributorRepository, null, null);
    }

    @Autowired
    public CommercialInvoiceServiceImpl(
            FacturaComercialRepository facturaRepository,
            CompanyRepository companyRepository,
            PagoComercialRepository pagoRepository,
            PrinterRepository printerRepository,
            DistributorRepository distributorRepository,
            FacturaEmitidaRepository facturaEmitidaRepository,
            GuiaDespachoRepository guiaDespachoRepository) {
        this.facturaRepository = facturaRepository;
        this.companyRepository = companyRepository;
        this.pagoRepository = pagoRepository;
        this.printerRepository = printerRepository;
        this.distributorRepository = distributorRepository;
        this.facturaEmitidaRepository = facturaEmitidaRepository;
        this.guiaDespachoRepository = guiaDespachoRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<CommercialInvoiceResponse> findAll() {
        List<FacturaComercial> invoices = facturaRepository.findAllByOrderByCreatedAtDesc();
        if (invoices.isEmpty()) {
            return List.of();
        }
        Map<Long, PaymentSummary> paymentSummaries = loadPaymentSummaries();
        Map<Long, Long> printerCounts = loadPrinterCounts();
        return invoices.stream()
                .map(invoice -> {
                    PaymentSummary summary = paymentSummaries.getOrDefault(invoice.getId(), PaymentSummary.EMPTY);
                    long printerCount = printerCounts.getOrDefault(invoice.getId(), 0L);
                    return toResponse(invoice, summary.count(), summary.total(), printerCount);
                })
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public CommercialInvoiceResponse findById(Long id) {
        FacturaComercial invoice = findEntityById(id);
        return buildSingleResponse(invoice);
    }

    @Override
    public FacturaComercial createEntity(CommercialInvoiceRequest request) {
        FacturaComercial invoice = new FacturaComercial();
        applyRequest(invoice, request);
        invoice.setCreatedAt(OffsetDateTime.now());
        return facturaRepository.save(invoice);
    }

    @Override
    public CommercialInvoiceResponse create(CommercialInvoiceRequest request) {
        FacturaComercial saved = createEntity(request);
        return toResponse(saved, 0L, BigDecimal.ZERO, 0L);
    }

    @Override
    public CommercialInvoiceResponse update(Long id, CommercialInvoiceRequest request) {
        FacturaComercial invoice = findEntityById(id);
        applyRequest(invoice, request);
        FacturaComercial saved = facturaRepository.save(invoice);
        settleCreditPrintersIfPaid(saved);
        return buildSingleResponse(saved);
    }

    @Override
    public CommercialInvoiceResponse complete(Long id, CommercialInvoiceCompleteRequest request) {
        FacturaComercial invoice = findEntityById(id);
        if (request != null) {
            if (request.getNumeroFactura() != null) {
                String numeroFactura = trimToNull(request.getNumeroFactura());
                if (numeroFactura != null
                        && facturaRepository.existsByNumeroFacturaIgnoreCaseAndIdNot(numeroFactura, invoice.getId())) {
                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "Ya existe una orden con el número " + numeroFactura + ".");
                }
                invoice.setNumeroFactura(numeroFactura);
            }
            if (request.getEmpresaId() != null) {
                Company company = companyRepository.findById(request.getEmpresaId())
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Company not found with id: " + request.getEmpresaId()));
                invoice.setCompany(company);
                invoice.setDistributor(null);
                invoice.setClient(null);
                invoice.setClienteComercial(null);
            }
            if (request.getMontoTotal() != null) {
                if (request.getMontoTotal().compareTo(BigDecimal.ZERO) < 0) {
                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "El monto total no puede ser negativo.");
                }
                invoice.setMontoTotal(request.getMontoTotal());
            }
        }

        if (trimToNull(invoice.getNumeroFactura()) == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El número de orden es obligatorio para completar la orden.");
        }
        if (invoice.getMontoTotal() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El monto total es obligatorio para completar la orden.");
        }
        if (invoice.getCompany() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La empresa es obligatoria para completar la orden.");
        }

        FacturaComercial saved = facturaRepository.save(invoice);
        return buildSingleResponse(saved);
    }

    @Override
    public CommercialInvoiceResponse markAsPaid(Long id) {
        FacturaComercial invoice = findEntityById(id);
        invoice.setEstadoCobro("PAGADO");
        FacturaComercial saved = facturaRepository.save(invoice);
        settleCreditPrintersIfPaid(saved);
        return buildSingleResponse(saved);
    }

    @Override
    public int settleCreditPrintersIfPaid(FacturaComercial invoice) {
        return settleCreditPrinters(invoice, printerRepository);
    }

    static int settleCreditPrinters(FacturaComercial invoice, PrinterRepository printerRepository) {
        if (invoice == null
                || invoice.getId() == null
                || printerRepository == null
                || !"PAGADO".equalsIgnoreCase(invoice.getEstadoCobro())) {
            return 0;
        }
        int updatedCount = 0;
        List<Printer> creditPrinters = printerRepository.findByFacturaComercial_IdAndStatus(
                invoice.getId(), PrinterStatus.A_CREDITO);
        if (creditPrinters != null && !creditPrinters.isEmpty()) {
            for (Printer printer : creditPrinters) {
                printer.setStatus(PrinterStatus.ENAJENADA);
                printer.setPaid(true);
            }
            printerRepository.saveAll(creditPrinters);
            updatedCount += creditPrinters.size();
        }
        List<Printer> consignmentPrinters = printerRepository.findByFacturaComercial_IdAndStatus(
                invoice.getId(), PrinterStatus.EN_CONSIGNACION);
        if (consignmentPrinters != null && !consignmentPrinters.isEmpty()) {
            List<Printer> toAssign = consignmentPrinters.stream()
                    .filter(p -> p.getClient() == null)
                    .toList();
            if (!toAssign.isEmpty()) {
                for (Printer printer : toAssign) {
                    printer.setStatus(PrinterStatus.ASIGNADA);
                    printer.setPaid(true);
                }
                printerRepository.saveAll(toAssign);
                updatedCount += toAssign.size();
            }
        }
        return updatedCount;
    }

    static boolean isProtectedCreditPrinter(Printer printer) {
        return printer != null && (printer.getStatus() == PrinterStatus.A_CREDITO
                || (printer.getStatus() == PrinterStatus.EN_CONSIGNACION
                && Boolean.TRUE.equals(printer.getEnajenacionAutorizada())));
    }

    @Override
    public void delete(Long id) {
        FacturaComercial invoice = findEntityById(id);
        List<Printer> linkedPrinters = printerRepository.findByFacturaComercial_IdOrderByFiscalSerialAsc(invoice.getId());
        if (linkedPrinters != null && linkedPrinters.stream().anyMatch(CommercialInvoiceServiceImpl::isProtectedCreditPrinter)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "No se puede eliminar la factura porque tiene impresoras en crédito o con permiso de enajenación vinculadas. Reasígnalas primero a otra factura.");
        }
        if (facturaEmitidaRepository != null && facturaEmitidaRepository.existsByFacturaComercial_Id(invoice.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "No se puede eliminar la orden porque tiene facturas emitidas.");
        }
        if (guiaDespachoRepository != null && guiaDespachoRepository.existsByFacturaComercial_Id(invoice.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "No se puede eliminar la orden porque tiene guías de despacho.");
        }
        printerRepository.clearFacturaComercialByFacturaId(invoice.getId());
        facturaRepository.delete(invoice);
    }

    @Override
    public CommercialInvoiceResponse syncPrinters(Long id, List<Long> printerIds) {
        FacturaComercial invoice = findEntityById(id);
        Set<Long> distinctIds = new LinkedHashSet<>();
        if (printerIds != null) {
            for (Long printerId : printerIds) {
                if (printerId == null) {
                    continue;
                }
                if (printerId <= 0) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Identificador de impresora inválido.");
                }
                distinctIds.add(printerId);
            }
        }

        if (!distinctIds.isEmpty()) {
            Set<Long> foundIds = printerRepository.findAllById(distinctIds).stream()
                    .map(com.aeg.core.printer.Printer::getId)
                    .collect(Collectors.toSet());
            for (Long expectedId : distinctIds) {
                if (!foundIds.contains(expectedId)) {
                    throw new ResourceNotFoundException("Printer not found with id: " + expectedId);
                }
            }
        }

        List<Printer> currentlyLinked = printerRepository.findByFacturaComercial_IdOrderByFiscalSerialAsc(invoice.getId());
        if (currentlyLinked != null) {
            for (Printer linked : currentlyLinked) {
                if (!distinctIds.contains(linked.getId()) && isProtectedCreditPrinter(linked)) {
                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "No se puede desvincular la impresora " + linked.getFiscalSerial()
                                    + " porque está en estatus A crédito o tiene permiso de enajenación aprobado. Reasígnala desde otra factura comercial.");
                }
            }
        }

        printerRepository.clearFacturaComercialByFacturaId(invoice.getId());
        if (!distinctIds.isEmpty()) {
            printerRepository.assignFacturaComercialByPrinterIds(invoice, distinctIds);
            assignUnassignedLinkedPrinters(invoice, distinctIds);
            settleCreditPrintersIfPaid(invoice);
        }
        return buildSingleResponse(invoice);
    }

    private void assignUnassignedLinkedPrinters(FacturaComercial invoice, Set<Long> printerIds) {
        if (distributorRepository == null || invoice.getCompany() == null || invoice.getCompany().getId() == null) {
            return;
        }
        List<Distributor> companyDistributors = distributorRepository.findByBranch_Company_Id(
                invoice.getCompany().getId());
        if (companyDistributors == null || companyDistributors.size() != 1) {
            return;
        }
        Distributor distributor = companyDistributors.get(0);
        boolean fullyPaid = "PAGADO".equalsIgnoreCase(invoice.getEstadoCobro());
        PrinterStatus targetStatus = fullyPaid ? PrinterStatus.ASIGNADA : PrinterStatus.EN_CONSIGNACION;

        List<Printer> toUpdate = printerRepository.findAllById(printerIds).stream()
                .filter(p -> p.getDistributor() == null
                        && p.getClient() == null
                        && (p.getStatus() == PrinterStatus.SIN_ASIGNAR || p.getStatus() == PrinterStatus.DE_FABRICA))
                .toList();
        if (toUpdate.isEmpty()) {
            return;
        }
        for (Printer printer : toUpdate) {
            printer.setDistributor(distributor);
            printer.setPaid(fullyPaid);
            printer.setStatus(targetStatus);
        }
        printerRepository.saveAll(toUpdate);
    }

    @Override
    public CommercialInvoiceResponse unlinkPrinter(Long id, Long printerId) {
        FacturaComercial invoice = findEntityById(id);
        if (printerId == null || printerId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Identificador de impresora inválido.");
        }
        printerRepository.findById(printerId).ifPresent(printer -> {
            Long linkedInvoiceId = printer.getFacturaComercial() != null
                    ? printer.getFacturaComercial().getId()
                    : null;
            if (Objects.equals(linkedInvoiceId, invoice.getId()) && isProtectedCreditPrinter(printer)) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "No se puede desvincular una impresora en estatus A crédito o con permiso de enajenación aprobado. Reasígnala desde otra factura comercial.");
            }
        });
        printerRepository.clearFacturaComercialByFacturaIdAndPrinterId(invoice.getId(), printerId);
        return buildSingleResponse(invoice);
    }

    private FacturaComercial findEntityById(Long id) {
        return facturaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Commercial invoice not found with id: " + id));
    }

    private void applyRequest(FacturaComercial target, CommercialInvoiceRequest request) {
        String numeroFactura = trimToNull(request.getNumeroFactura());
        if (numeroFactura != null) {
            boolean duplicate = target.getId() == null
                    ? facturaRepository.existsByNumeroFacturaIgnoreCase(numeroFactura)
                    : facturaRepository.existsByNumeroFacturaIgnoreCaseAndIdNot(numeroFactura, target.getId());
            if (duplicate) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Ya existe una orden con el número " + numeroFactura + ".");
            }
        }
        Long empresaId = request.getEmpresaId();
        if (empresaId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La empresa es obligatoria.");
        }
        if (request.getMontoTotal() != null && request.getMontoTotal().compareTo(BigDecimal.ZERO) < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El monto total no puede ser negativo.");
        }
        String modalidad = normalizeRequiredEnum(request.getModalidad(), ALLOWED_MODALIDADES, "modalidad");
        String estadoCobro = normalizeRequiredEnum(request.getEstadoCobro(), ALLOWED_ESTADOS_COBRO, "estadoCobro");

        Company company = companyRepository.findById(empresaId)
                .orElseThrow(() -> new ResourceNotFoundException("Company not found with id: " + empresaId));

        target.setCompany(company);
        target.setDistributor(null);
        target.setClient(null);
        target.setClienteComercial(null);
        target.setNumeroFactura(numeroFactura);
        target.setModalidad(modalidad);
        target.setEstadoCobro(estadoCobro);
        target.setMontoTotal(request.getMontoTotal());
    }

    private CommercialInvoiceResponse buildSingleResponse(FacturaComercial invoice) {
        long paymentCount = pagoRepository.countByFacturaComercial_Id(invoice.getId());
        BigDecimal paidAmountTotal = pagoRepository.findByFacturaComercial_Id(invoice.getId()).stream()
                .map(PagoComercial::getMonto)
                .filter(amount -> amount != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long printerCount = printerRepository.countByFacturaComercial_Id(invoice.getId());
        return toResponse(invoice, paymentCount, paidAmountTotal, printerCount);
    }

    private Map<Long, PaymentSummary> loadPaymentSummaries() {
        Map<Long, PaymentSummary> map = new HashMap<>();
        for (Object[] row : pagoRepository.summarizePaymentsByFacturaComercialId()) {
            if (row != null && row.length >= 3 && row[0] instanceof Number invoiceId && row[1] instanceof Number count) {
                BigDecimal total = toBigDecimal(row[2]);
                map.put(invoiceId.longValue(), new PaymentSummary(count.longValue(), total));
            }
        }
        return map;
    }

    private Map<Long, Long> loadPrinterCounts() {
        Map<Long, Long> map = new HashMap<>();
        for (Object[] row : printerRepository.countPrintersGroupedByFacturaComercialId()) {
            if (row != null && row.length >= 2 && row[0] instanceof Number invoiceId && row[1] instanceof Number count) {
                map.put(invoiceId.longValue(), count.longValue());
            }
        }
        return map;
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

    private static String normalizeRequiredEnum(String value, Set<String> allowed, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El campo " + fieldName + " es obligatorio.");
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Valor inválido para " + fieldName + ": " + value);
        }
        return normalized;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    static String resolveCompanyDisplayName(Company company) {
        if (company == null) {
            return null;
        }
        String businessName = trimToNull(company.getBusinessName());
        if (businessName != null) {
            return businessName;
        }
        return trimToNull(company.getRif());
    }

    static String resolveBranchDisplayName(Branch branch) {
        return branch != null ? resolveCompanyDisplayName(branch.getCompany()) : null;
    }

    static String resolveRecipientDisplayName(FacturaComercial invoice) {
        if (invoice == null) {
            return null;
        }
        if (invoice.getCompany() != null) {
            String name = resolveCompanyDisplayName(invoice.getCompany());
            if (name != null) {
                return name;
            }
        }
        if (invoice.getDistributor() != null) {
            String name = resolveBranchDisplayName(invoice.getDistributor().getBranch());
            if (name != null) {
                return name;
            }
        }
        if (invoice.getClient() != null) {
            String name = resolveBranchDisplayName(invoice.getClient().getBranch());
            if (name != null) {
                return name;
            }
        }
        ClienteComercial legacy = invoice.getClienteComercial();
        return legacy != null ? legacy.getNombre() : null;
    }

    static boolean isCompleted(FacturaComercial invoice) {
        if (invoice == null || invoice.getCompany() == null || invoice.getMontoTotal() == null) {
            return false;
        }
        if (invoice.isFacturacionAutomatica()) {
            return true;
        }
        return trimToNull(invoice.getNumeroFactura()) != null;
    }

    private static CommercialInvoiceResponse toResponse(
            FacturaComercial invoice,
            long paymentCount,
            BigDecimal paidAmountTotal,
            long printerCount) {
        Company company = invoice.getCompany();
        ClienteComercial legacy = invoice.getClienteComercial();
        String companyName = company != null ? resolveCompanyDisplayName(company) : null;
        String companyRif = company != null ? trimToNull(company.getRif()) : null;
        String recipientName = resolveRecipientDisplayName(invoice);
        BigDecimal safePaid = paidAmountTotal != null ? paidAmountTotal : BigDecimal.ZERO;
        BigDecimal montoTotal = invoice.getMontoTotal();
        BigDecimal remainingBalance = montoTotal != null
                ? montoTotal.subtract(safePaid).max(BigDecimal.ZERO)
                : null;
        return CommercialInvoiceResponse.builder()
                .id(invoice.getId())
                .numeroFactura(invoice.getNumeroFactura())
                .empresaId(company != null ? company.getId() : null)
                .empresaNombre(companyName)
                .empresaRif(companyRif)
                .clienteComercialId(legacy != null ? legacy.getId() : null)
                .clienteComercialNombre(recipientName)
                .modalidad(invoice.getModalidad())
                .estadoCobro(invoice.getEstadoCobro())
                .montoTotal(montoTotal)
                .remainingBalance(remainingBalance)
                .createdAt(invoice.getCreatedAt())
                .paymentCount(paymentCount)
                .paidAmountTotal(safePaid)
                .printerCount(printerCount)
                .completada(isCompleted(invoice))
                .facturacionAutomatica(invoice.isFacturacionAutomatica())
                .montoMinimo(invoice.getMontoMinimo())
                .build();
    }

    private record PaymentSummary(long count, BigDecimal total) {
        private static final PaymentSummary EMPTY = new PaymentSummary(0L, BigDecimal.ZERO);
    }
}
