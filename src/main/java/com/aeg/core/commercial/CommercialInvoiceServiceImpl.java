package com.aeg.core.commercial;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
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
import com.aeg.core.commercial.dto.CommercialInvoiceItemRequest;
import com.aeg.core.commercial.dto.CommercialInvoiceRequest;
import com.aeg.core.commercial.dto.CommercialInvoiceResponse;
import com.aeg.core.company.Company;
import com.aeg.core.company.CompanyRepository;
import com.aeg.core.distributor.Distributor;
import com.aeg.core.distributor.DistributorRepository;
import com.aeg.core.printer.Printer;
import com.aeg.core.printer.PrinterRepository;
import com.aeg.core.printer.PrinterStatus;
import com.aeg.core.printermodel.PrinterModel;
import com.aeg.core.printermodel.PrinterModelRepository;
import com.aeg.core.servicecenter.ResourceNotFoundException;

@Service
@Transactional
public class CommercialInvoiceServiceImpl implements CommercialInvoiceService {

    public static final String ETAPA_BORRADOR = "BORRADOR";
    public static final String ETAPA_ESPERANDO_PAGO_MINIMO = "ESPERANDO_PAGO_MINIMO";
    public static final String ETAPA_LISTA_DESPACHO = "LISTA_DESPACHO";
    public static final String ETAPA_EN_COBRANZA = "EN_COBRANZA";
    public static final String ETAPA_POR_NUMERAR = "POR_NUMERAR";
    public static final String ETAPA_COMPLETADA = "COMPLETADA";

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
    private final FacturaComercialItemRepository itemRepository;
    private final GuiaDespachoItemRepository guiaItemRepository;
    private final FacturaEmitidaItemRepository facturaEmitidaItemRepository;
    private final PrinterModelRepository printerModelRepository;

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
        this(facturaRepository, companyRepository, pagoRepository, printerRepository,
                distributorRepository, null, null, null, null, null, null);
    }

    public CommercialInvoiceServiceImpl(
            FacturaComercialRepository facturaRepository,
            CompanyRepository companyRepository,
            PagoComercialRepository pagoRepository,
            PrinterRepository printerRepository,
            DistributorRepository distributorRepository,
            FacturaEmitidaRepository facturaEmitidaRepository,
            GuiaDespachoRepository guiaDespachoRepository) {
        this(facturaRepository, companyRepository, pagoRepository, printerRepository,
                distributorRepository, facturaEmitidaRepository, guiaDespachoRepository,
                null, null, null, null);
    }

    @Autowired
    public CommercialInvoiceServiceImpl(
            FacturaComercialRepository facturaRepository,
            CompanyRepository companyRepository,
            PagoComercialRepository pagoRepository,
            PrinterRepository printerRepository,
            DistributorRepository distributorRepository,
            FacturaEmitidaRepository facturaEmitidaRepository,
            GuiaDespachoRepository guiaDespachoRepository,
            FacturaComercialItemRepository itemRepository,
            GuiaDespachoItemRepository guiaItemRepository,
            FacturaEmitidaItemRepository facturaEmitidaItemRepository,
            PrinterModelRepository printerModelRepository) {
        this.facturaRepository = facturaRepository;
        this.companyRepository = companyRepository;
        this.pagoRepository = pagoRepository;
        this.printerRepository = printerRepository;
        this.distributorRepository = distributorRepository;
        this.facturaEmitidaRepository = facturaEmitidaRepository;
        this.guiaDespachoRepository = guiaDespachoRepository;
        this.itemRepository = itemRepository;
        this.guiaItemRepository = guiaItemRepository;
        this.facturaEmitidaItemRepository = facturaEmitidaItemRepository;
        this.printerModelRepository = printerModelRepository;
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
        Map<Long, Integer> totalUnitsByOrder = loadTotalUnitsByOrder();
        Map<Long, Integer> dispatchedUnitsByOrder = loadDispatchedUnitsByOrder();
        Map<Long, Integer> billedUnitsByOrder = loadBilledUnitsByOrder();
        Map<Long, EmittedSummary> emittedByOrder = loadEmittedSummaries();

        return invoices.stream()
                .map(invoice -> {
                    Long id = invoice.getId();
                    PaymentSummary payment = paymentSummaries.getOrDefault(id, PaymentSummary.EMPTY);
                    long printerCount = printerCounts.getOrDefault(id, 0L);
                    OrderBillingStats stats = new OrderBillingStats(
                            totalUnitsByOrder.getOrDefault(id, 0),
                            dispatchedUnitsByOrder.getOrDefault(id, 0),
                            billedUnitsByOrder.getOrDefault(id, 0),
                            emittedByOrder.getOrDefault(id, EmittedSummary.EMPTY));
                    return toResponse(invoice, payment.count(), payment.total(), printerCount, stats);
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
        applyRequest(invoice, request, true);
        invoice.setCreatedAt(OffsetDateTime.now());
        FacturaComercial saved = facturaRepository.save(invoice);
        if (request.getItems() != null && !request.getItems().isEmpty()) {
            saveOrderItems(saved, request.getItems());
        }
        return saved;
    }

    @Override
    public CommercialInvoiceResponse create(CommercialInvoiceRequest request) {
        FacturaComercial saved = createEntity(request);
        if (saved.getId() != null) {
            return buildSingleResponse(saved);
        }
        int inlineUnits = request.getItems() == null
                ? 0
                : request.getItems().stream()
                        .filter(Objects::nonNull)
                        .mapToInt(i -> i.getCantidad() != null ? i.getCantidad() : 0)
                        .sum();
        OrderBillingStats stats = new OrderBillingStats(inlineUnits, 0, 0, EmittedSummary.EMPTY);
        return toResponse(saved, 0L, BigDecimal.ZERO, 0L, stats);
    }

    @Override
    public CommercialInvoiceResponse update(Long id, CommercialInvoiceRequest request) {
        FacturaComercial invoice = findEntityById(id);
        applyRequest(invoice, request, false);
        if (request.getItems() != null) {
            if (guiaDespachoRepository != null && guiaDespachoRepository.existsByFacturaComercial_Id(invoice.getId())) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "No se pueden reemplazar las líneas de la orden porque ya tiene guías de despacho.");
            }
            if (itemRepository != null) {
                itemRepository.deleteByFacturaComercial_Id(invoice.getId());
                itemRepository.flush();
                if (!request.getItems().isEmpty()) {
                    saveOrderItems(invoice, request.getItems());
                }
            }
        }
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

    static void syncCollectionStatusFromTotals(FacturaComercial invoice, BigDecimal paidTotal) {
        if (invoice == null) {
            return;
        }
        if ("SIN_CARGO".equalsIgnoreCase(invoice.getEstadoCobro())) {
            return;
        }
        BigDecimal total = invoice.getMontoTotal();
        BigDecimal safePaid = paidTotal != null ? paidTotal : BigDecimal.ZERO;
        if (total != null && total.signum() > 0) {
            if (safePaid.compareTo(total) >= 0) {
                invoice.setEstadoCobro("PAGADO");
            } else if (safePaid.signum() > 0) {
                invoice.setEstadoCobro("PAGO_PARCIAL");
            } else {
                invoice.setEstadoCobro("PENDIENTE_PAGO");
            }
        }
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

    private void applyRequest(FacturaComercial target, CommercialInvoiceRequest request, boolean isCreate) {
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
        if (request.getMontoMinimo() != null && request.getMontoMinimo().compareTo(BigDecimal.ZERO) < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El monto mínimo no puede ser negativo.");
        }
        if (request.getUnidadesMinimas() != null && request.getUnidadesMinimas() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Las unidades mínimas no pueden ser negativas.");
        }

        List<CommercialInvoiceItemRequest> items = request.getItems();
        boolean hasInlineItems = items != null && !items.isEmpty();
        if (hasInlineItems) {
            validateInlineItems(items);
        }

        String modalidad = (request.getModalidad() == null || request.getModalidad().isBlank())
                ? (target.getModalidad() != null && !target.getModalidad().isBlank() ? target.getModalidad() : "VENTA")
                : normalizeRequiredEnum(request.getModalidad(), ALLOWED_MODALIDADES, "modalidad");

        String estadoCobro;
        if (request.getEstadoCobro() == null || request.getEstadoCobro().isBlank()) {
            estadoCobro = isCreate
                    ? "PENDIENTE_PAGO"
                    : (target.getEstadoCobro() != null && !target.getEstadoCobro().isBlank()
                            ? target.getEstadoCobro()
                            : "PENDIENTE_PAGO");
        } else {
            estadoCobro = normalizeRequiredEnum(request.getEstadoCobro(), ALLOWED_ESTADOS_COBRO, "estadoCobro");
        }

        Company company = companyRepository.findById(empresaId)
                .orElseThrow(() -> new ResourceNotFoundException("Company not found with id: " + empresaId));

        target.setCompany(company);
        target.setDistributor(null);
        target.setClient(null);
        target.setClienteComercial(null);
        target.setNumeroFactura(numeroFactura);
        target.setModalidad(modalidad);
        target.setEstadoCobro(estadoCobro);

        if (hasInlineItems) {
            BigDecimal computedTotal = items.stream()
                    .map(i -> i.getPrecioUnitario().multiply(BigDecimal.valueOf(i.getCantidad())))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            target.setMontoTotal(computedTotal);
        } else if (request.getMontoTotal() != null || isCreate) {
            target.setMontoTotal(request.getMontoTotal());
        }

        if (request.getUnidadesMinimas() != null || isCreate) {
            target.setUnidadesMinimas(request.getUnidadesMinimas());
        }

        if (request.getMontoMinimo() != null) {
            target.setMontoMinimo(request.getMontoMinimo());
        } else if (hasInlineItems && request.getUnidadesMinimas() != null) {
            target.setMontoMinimo(computeMinimumAmountFromUnits(items, request.getUnidadesMinimas()));
        } else if (isCreate) {
            target.setMontoMinimo(null);
        }

        if (request.getEstrategiaFacturacion() != null && !request.getEstrategiaFacturacion().isBlank()) {
            target.setEstrategiaFacturacion(
                    FacturacionAutomaticaService.normalizeRequiredStrategy(request.getEstrategiaFacturacion()));
        } else if (isCreate || target.getEstrategiaFacturacion() == null || target.getEstrategiaFacturacion().isBlank()) {
            target.setEstrategiaFacturacion(FacturacionAutomaticaService.ESTRATEGIA_FIFO);
        }

        if (request.getFacturacionAutomatica() != null) {
            target.setFacturacionAutomatica(request.getFacturacionAutomatica());
        } else if (isCreate) {
            target.setFacturacionAutomatica(hasInlineItems || numeroFactura == null);
        }

        if (request.getNotas() != null || isCreate) {
            target.setNotas(trimToNull(request.getNotas()));
        }
    }

    private void validateInlineItems(List<CommercialInvoiceItemRequest> items) {
        for (CommercialInvoiceItemRequest item : items) {
            if (item == null || item.getModeloId() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cada línea debe indicar un modelo.");
            }
            if (item.getCantidad() == null || item.getCantidad() <= 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La cantidad de cada línea debe ser mayor a cero.");
            }
            if (item.getPrecioUnitario() == null || item.getPrecioUnitario().signum() < 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El precio unitario no puede ser negativo.");
            }
        }
    }

    private void saveOrderItems(FacturaComercial order, List<CommercialInvoiceItemRequest> items) {
        if (itemRepository == null || printerModelRepository == null) {
            return;
        }
        Set<Long> modelIds = items.stream()
                .map(CommercialInvoiceItemRequest::getModeloId)
                .collect(Collectors.toSet());
        Map<Long, PrinterModel> modelsById = printerModelRepository.findAllById(modelIds).stream()
                .collect(Collectors.toMap(PrinterModel::getId, m -> m));

        OffsetDateTime now = OffsetDateTime.now();
        List<FacturaComercialItem> entities = new ArrayList<>(items.size());
        for (CommercialInvoiceItemRequest req : items) {
            PrinterModel model = modelsById.get(req.getModeloId());
            if (model == null) {
                throw new ResourceNotFoundException("Printer model not found with id: " + req.getModeloId());
            }
            FacturaComercialItem entity = new FacturaComercialItem();
            entity.setFacturaComercial(order);
            entity.setModel(model);
            entity.setCantidad(req.getCantidad());
            entity.setPrecioUnitario(req.getPrecioUnitario());
            entity.setCreatedAt(now);
            entities.add(entity);
        }
        itemRepository.saveAll(entities);
    }

    static BigDecimal computeMinimumAmountFromUnits(
            List<CommercialInvoiceItemRequest> items,
            int minimumUnits) {
        if (minimumUnits <= 0 || items == null || items.isEmpty()) {
            return BigDecimal.ZERO;
        }
        int remaining = minimumUnits;
        BigDecimal sum = BigDecimal.ZERO;
        for (CommercialInvoiceItemRequest item : items) {
            if (remaining <= 0) {
                break;
            }
            int take = Math.min(remaining, item.getCantidad());
            sum = sum.add(item.getPrecioUnitario().multiply(BigDecimal.valueOf(take)));
            remaining -= take;
        }
        return sum;
    }

    private CommercialInvoiceResponse buildSingleResponse(FacturaComercial invoice) {
        Long id = invoice.getId();
        long paymentCount = pagoRepository.countByFacturaComercial_Id(id);
        BigDecimal paidAmountTotal = pagoRepository.findByFacturaComercial_Id(id).stream()
                .map(PagoComercial::getMonto)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long printerCount = printerRepository.countByFacturaComercial_Id(id);

        int totalUnits = 0;
        if (itemRepository != null) {
            Long raw = itemRepository.sumUnitsByOrdenId(id);
            totalUnits = raw != null ? raw.intValue() : 0;
        }
        int dispatchedUnits = guiaItemRepository != null
                ? (int) guiaItemRepository.countDispatchedByOrdenId(id)
                : 0;
        int billedUnits = facturaEmitidaItemRepository != null
                ? (int) facturaEmitidaItemRepository.countBilledByOrdenId(id)
                : 0;
        EmittedSummary emitted = loadSingleEmittedSummary(id);

        OrderBillingStats stats = new OrderBillingStats(totalUnits, dispatchedUnits, billedUnits, emitted);
        return toResponse(invoice, paymentCount, paidAmountTotal, printerCount, stats);
    }

    private EmittedSummary loadSingleEmittedSummary(Long ordenId) {
        if (facturaEmitidaRepository == null) {
            return EmittedSummary.EMPTY;
        }
        List<Object[]> rows = facturaEmitidaRepository.summarizeEmittedForOrden(ordenId);
        if (rows == null || rows.isEmpty()) {
            return EmittedSummary.EMPTY;
        }
        Object[] row = rows.get(0);
        if (row != null && row.length >= 3) {
            long count = row[0] instanceof Number n ? n.longValue() : 0L;
            BigDecimal total = toBigDecimal(row[1]);
            long unnumbered = row[2] instanceof Number n ? n.longValue() : 0L;
            return new EmittedSummary(count, total, unnumbered);
        }
        return EmittedSummary.EMPTY;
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

    private Map<Long, Integer> loadTotalUnitsByOrder() {
        if (itemRepository == null) {
            return Map.of();
        }
        Map<Long, Integer> map = new HashMap<>();
        for (Object[] row : itemRepository.summarizeUnitsByOrdenId()) {
            if (row != null && row.length >= 2 && row[0] instanceof Number id && row[1] instanceof Number qty) {
                map.put(id.longValue(), qty.intValue());
            }
        }
        return map;
    }

    private Map<Long, Integer> loadDispatchedUnitsByOrder() {
        if (guiaItemRepository == null) {
            return Map.of();
        }
        Map<Long, Integer> map = new HashMap<>();
        for (Object[] row : guiaItemRepository.countDispatchedGroupedByOrdenId()) {
            if (row != null && row.length >= 2 && row[0] instanceof Number id && row[1] instanceof Number count) {
                map.put(id.longValue(), count.intValue());
            }
        }
        return map;
    }

    private Map<Long, Integer> loadBilledUnitsByOrder() {
        if (facturaEmitidaItemRepository == null) {
            return Map.of();
        }
        Map<Long, Integer> map = new HashMap<>();
        for (Object[] row : facturaEmitidaItemRepository.countBilledGroupedByOrdenId()) {
            if (row != null && row.length >= 2 && row[0] instanceof Number id && row[1] instanceof Number count) {
                map.put(id.longValue(), count.intValue());
            }
        }
        return map;
    }

    private Map<Long, EmittedSummary> loadEmittedSummaries() {
        if (facturaEmitidaRepository == null) {
            return Map.of();
        }
        Map<Long, EmittedSummary> map = new HashMap<>();
        for (Object[] row : facturaEmitidaRepository.summarizeEmittedByOrdenId()) {
            if (row != null && row.length >= 4 && row[0] instanceof Number id) {
                long count = row[1] instanceof Number n ? n.longValue() : 0L;
                BigDecimal total = toBigDecimal(row[2]);
                long unnumbered = row[3] instanceof Number n ? n.longValue() : 0L;
                map.put(id.longValue(), new EmittedSummary(count, total, unnumbered));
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

    static String resolveEtapaOperativa(
            FacturaComercial invoice,
            OrderBillingStats stats,
            boolean minimoCubierto) {
        if (stats.totalUnits() <= 0) {
            if ("PAGADO".equalsIgnoreCase(invoice.getEstadoCobro()) && trimToNull(invoice.getNumeroFactura()) != null) {
                return ETAPA_COMPLETADA;
            }
            return ETAPA_BORRADOR;
        }
        if (stats.dispatchedUnits() < stats.totalUnits()) {
            return minimoCubierto ? ETAPA_LISTA_DESPACHO : ETAPA_ESPERANDO_PAGO_MINIMO;
        }
        if (stats.billedUnits() < stats.dispatchedUnits()) {
            return ETAPA_EN_COBRANZA;
        }
        if (stats.emitted().unnumberedCount() > 0) {
            return ETAPA_POR_NUMERAR;
        }
        return ETAPA_COMPLETADA;
    }

    private static CommercialInvoiceResponse toResponse(
            FacturaComercial invoice,
            long paymentCount,
            BigDecimal paidAmountTotal,
            long printerCount,
            OrderBillingStats stats) {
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
        BigDecimal montoFacturado = stats.emitted().total();
        BigDecimal saldoPorFacturar = safePaid.subtract(montoFacturado).max(BigDecimal.ZERO);
        BigDecimal montoMinimo = invoice.getMontoMinimo();
        boolean minimoCubierto = montoMinimo == null
                || montoMinimo.signum() <= 0
                || safePaid.compareTo(montoMinimo) >= 0;
        boolean puedeDespachar = stats.totalUnits() > stats.dispatchedUnits() && minimoCubierto;
        int enConsignacion = Math.max(0, stats.dispatchedUnits() - stats.billedUnits());
        String etapaOperativa = resolveEtapaOperativa(invoice, stats, minimoCubierto);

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
                .montoMinimo(montoMinimo)
                .unidadesMinimas(invoice.getUnidadesMinimas())
                .estrategiaFacturacion(FacturacionAutomaticaService.normalizeStrategyOrDefault(
                        invoice.getEstrategiaFacturacion()))
                .notas(invoice.getNotas())
                .unidadesTotales(stats.totalUnits())
                .unidadesDespachadas(stats.dispatchedUnits())
                .unidadesFacturadas(stats.billedUnits())
                .unidadesEnConsignacion(enConsignacion)
                .montoFacturado(montoFacturado)
                .saldoPorFacturar(saldoPorFacturar)
                .minimoCubierto(minimoCubierto)
                .puedeDespachar(puedeDespachar)
                .facturasEmitidasCount(stats.emitted().count())
                .facturasSinNumeroCount(stats.emitted().unnumberedCount())
                .etapaOperativa(etapaOperativa)
                .build();
    }

    private record PaymentSummary(long count, BigDecimal total) {
        private static final PaymentSummary EMPTY = new PaymentSummary(0L, BigDecimal.ZERO);
    }

    private record EmittedSummary(long count, BigDecimal total, long unnumberedCount) {
        private static final EmittedSummary EMPTY = new EmittedSummary(0L, BigDecimal.ZERO, 0L);
    }

    record OrderBillingStats(int totalUnits, int dispatchedUnits, int billedUnits, EmittedSummary emitted) {
    }
}
