package com.aeg.core.commercial;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.aeg.core.commercial.dto.BillingEvaluationResponse;
import com.aeg.core.commercial.dto.DispatchGuideItemRequest;
import com.aeg.core.commercial.dto.DispatchGuideItemResponse;
import com.aeg.core.commercial.dto.DispatchGuideRequest;
import com.aeg.core.commercial.dto.DispatchGuideResponse;
import com.aeg.core.commercial.dto.DispatchablePrinterResponse;
import com.aeg.core.distributor.Distributor;
import com.aeg.core.distributor.DistributorRepository;
import com.aeg.core.printer.Printer;
import com.aeg.core.printer.PrinterRepository;
import com.aeg.core.printer.PrinterStatus;
import com.aeg.core.security.SecurityScopeService;
import com.aeg.core.security.User;
import com.aeg.core.servicecenter.ResourceNotFoundException;

@Service
@Transactional
public class DispatchGuideService {

    private final FacturaComercialRepository facturaRepository;
    private final FacturaComercialItemRepository itemRepository;
    private final GuiaDespachoRepository guiaRepository;
    private final GuiaDespachoItemRepository guiaItemRepository;
    private final PrinterRepository printerRepository;
    private final PagoComercialRepository pagoRepository;
    private final FacturacionAutomaticaService facturacionAutomaticaService;
    private final FacturaEmitidaItemRepository facturaEmitidaItemRepository;
    private final DistributorRepository distributorRepository;
    private final SecurityScopeService securityScope;

    public DispatchGuideService(
            FacturaComercialRepository facturaRepository,
            FacturaComercialItemRepository itemRepository,
            GuiaDespachoRepository guiaRepository,
            GuiaDespachoItemRepository guiaItemRepository,
            PrinterRepository printerRepository,
            PagoComercialRepository pagoRepository,
            FacturacionAutomaticaService facturacionAutomaticaService) {
        this(
                facturaRepository,
                itemRepository,
                guiaRepository,
                guiaItemRepository,
                printerRepository,
                pagoRepository,
                facturacionAutomaticaService,
                null,
                null,
                null);
    }

    @Autowired
    public DispatchGuideService(
            FacturaComercialRepository facturaRepository,
            FacturaComercialItemRepository itemRepository,
            GuiaDespachoRepository guiaRepository,
            GuiaDespachoItemRepository guiaItemRepository,
            PrinterRepository printerRepository,
            PagoComercialRepository pagoRepository,
            FacturacionAutomaticaService facturacionAutomaticaService,
            FacturaEmitidaItemRepository facturaEmitidaItemRepository,
            DistributorRepository distributorRepository,
            SecurityScopeService securityScope) {
        this.facturaRepository = facturaRepository;
        this.itemRepository = itemRepository;
        this.guiaRepository = guiaRepository;
        this.guiaItemRepository = guiaItemRepository;
        this.printerRepository = printerRepository;
        this.pagoRepository = pagoRepository;
        this.facturacionAutomaticaService = facturacionAutomaticaService;
        this.facturaEmitidaItemRepository = facturaEmitidaItemRepository;
        this.distributorRepository = distributorRepository;
        this.securityScope = securityScope;
    }

    @Transactional(readOnly = true)
    public List<DispatchGuideResponse> list(Long ordenId) {
        requireOrden(ordenId);
        List<GuiaDespacho> guides = guiaRepository.findByFacturaComercial_IdOrderByIdAsc(ordenId);
        Map<Long, List<GuiaDespachoItem>> itemsByGuide = guiaItemRepository.findByOrdenId(ordenId).stream()
                .collect(Collectors.groupingBy(item -> item.getGuiaDespacho().getId()));
        Map<Long, FacturaEmitidaItem> billedByGuideItemId = loadBilledMap(ordenId);
        return guides.stream()
                .map(guide -> toResponse(
                        guide,
                        itemsByGuide.getOrDefault(guide.getId(), List.of()),
                        billedByGuideItemId,
                        null))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DispatchablePrinterResponse> listAvailablePrinters(Long ordenId) {
        requireOrden(ordenId);
        List<FacturaComercialItem> lines = itemRepository.findByFacturaComercialIdWithModel(ordenId);
        if (lines.isEmpty()) {
            return List.of();
        }
        Set<Long> modelIds = lines.stream()
                .map(line -> line.getModel() != null ? line.getModel().getId() : null)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (modelIds.isEmpty()) {
            return List.of();
        }
        return printerRepository.findDispatchableForOrder(ordenId, modelIds).stream()
                .map(printer -> DispatchablePrinterResponse.builder()
                        .id(printer.getId())
                        .fiscalSerial(printer.getFiscalSerial())
                        .modelId(printer.getModelId())
                        .modelCode(printer.getModel() != null ? printer.getModel().getModelCode() : null)
                        .status(printer.getStatus() != null ? printer.getStatus().getValue() : null)
                        .boxNumber(printer.getBox() != null ? printer.getBox().getBoxNumber() : null)
                        .alreadyLinkedToOrder(Objects.equals(printer.getFacturaComercialId(), ordenId))
                        .build())
                .toList();
    }

    public DispatchGuideResponse create(Long ordenId, DispatchGuideRequest request) {
        FacturaComercial orden = facturaRepository.findByIdForUpdate(ordenId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Commercial invoice not found with id: " + ordenId));

        String nroGuia = trimToNull(request.getNroGuia());
        if (nroGuia == null) {
            nroGuia = generateNextGuideNumber();
        } else if (guiaRepository.existsByNroGuiaIgnoreCase(nroGuia)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ya existe una guía con el número " + nroGuia + ".");
        }

        List<DispatchGuideItemRequest> requested = request.getItems() == null ? List.of() : request.getItems();
        if (requested.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La guía debe incluir al menos una impresora.");
        }

        if (orden.getMontoMinimo() != null && orden.getMontoMinimo().signum() > 0) {
            BigDecimal pagado = pagoRepository.sumMontoByFacturaComercialId(ordenId);
            if (pagado == null) {
                pagado = BigDecimal.ZERO;
            }
            if (pagado.compareTo(orden.getMontoMinimo()) < 0) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "El saldo abonado no cubre el monto mínimo de despacho.");
            }
        }

        Set<Long> printerIds = new HashSet<>();
        Set<Long> lineIds = new HashSet<>();
        Map<Long, Integer> requestedByLine = new HashMap<>();
        for (DispatchGuideItemRequest item : requested) {
            if (item == null || item.getImpresoraId() == null || item.getFacturaComercialItemId() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cada ítem de la guía requiere impresora y línea.");
            }
            if (!printerIds.add(item.getImpresoraId())) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "La impresora " + item.getImpresoraId() + " está repetida en la guía.");
            }
            lineIds.add(item.getFacturaComercialItemId());
            requestedByLine.merge(item.getFacturaComercialItemId(), 1, Integer::sum);
        }

        Map<Long, FacturaComercialItem> lines = itemRepository.findAllByIdInWithModel(lineIds).stream()
                .collect(Collectors.toMap(FacturaComercialItem::getId, Function.identity()));
        Map<Long, Printer> printers = printerRepository.findAllById(printerIds).stream()
                .collect(Collectors.toMap(Printer::getId, Function.identity()));

        Distributor resolvedDistributor = resolveDistributor(orden, request.getDistributorId());
        List<Printer> printersToUpdate = new ArrayList<>();

        for (DispatchGuideItemRequest item : requested) {
            FacturaComercialItem line = lines.get(item.getFacturaComercialItemId());
            if (line == null) {
                throw new ResourceNotFoundException(
                        "Commercial invoice item not found with id: " + item.getFacturaComercialItemId());
            }
            if (line.getFacturaComercial() == null || !ordenId.equals(line.getFacturaComercial().getId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La línea no pertenece a esta orden.");
            }
            Printer printer = printers.get(item.getImpresoraId());
            if (printer == null) {
                throw new ResourceNotFoundException("Printer not found with id: " + item.getImpresoraId());
            }

            boolean linkedToThisOrder = Objects.equals(printer.getFacturaComercialId(), ordenId);
            boolean availableStock = printer.getFacturaComercialId() == null
                    && printer.getDistributor() == null
                    && printer.getClient() == null
                    && (printer.getStatus() == PrinterStatus.SIN_ASIGNAR
                    || printer.getStatus() == PrinterStatus.DE_FABRICA);

            if (!linkedToThisOrder && !availableStock) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "La impresora " + printer.getFiscalSerial()
                                + " no está disponible en almacén ni vinculada a esta orden.");
            }

            Long lineModelId = line.getModel() == null ? null : line.getModel().getId();
            if (printer.getModelId() == null || !printer.getModelId().equals(lineModelId)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "La impresora " + printer.getFiscalSerial() + " no corresponde al modelo de la línea.");
            }
            if (guiaItemRepository.existsByImpresora_Id(printer.getId())) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "La impresora " + printer.getFiscalSerial() + " ya fue despachada.");
            }

            // Al despachar: vincula la impresora a la orden y a la distribuidora en estado EN_CONSIGNACION (no pagada).
            // El motor de facturación inmediatamente promocionará a ASIGNADA (paid=true) las que quepan en lo abonado.
            printer.setFacturaComercial(orden);
            if (resolvedDistributor != null && printer.getDistributor() == null) {
                printer.setDistributor(resolvedDistributor);
            }
            if (printer.getStatus() == PrinterStatus.SIN_ASIGNAR
                    || printer.getStatus() == PrinterStatus.DE_FABRICA
                    || (printer.getStatus() == PrinterStatus.ASIGNADA && !Boolean.TRUE.equals(printer.getPaid()))) {
                printer.setStatus(PrinterStatus.EN_CONSIGNACION);
                printer.setPaid(Boolean.FALSE);
            }
            printersToUpdate.add(printer);
        }

        for (Map.Entry<Long, Integer> entry : requestedByLine.entrySet()) {
            FacturaComercialItem line = lines.get(entry.getKey());
            long already = guiaItemRepository.countByFacturaComercialItem_Id(entry.getKey());
            if (already + entry.getValue() > line.getCantidad()) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "La línea no admite más impresoras: la cantidad pactada es " + line.getCantidad() + ".");
            }
        }

        if (!printersToUpdate.isEmpty()) {
            printerRepository.saveAll(printersToUpdate);
        }

        OffsetDateTime now = OffsetDateTime.now();
        GuiaDespacho guide = new GuiaDespacho();
        guide.setNroGuia(nroGuia);
        guide.setFacturaComercial(orden);
        guide.setDistributor(resolvedDistributor);
        guide.setCreatedBy(resolveCurrentUserOrNull());
        guide.setNotas(trimToNull(request.getNotas()));
        guide.setFechaDespacho(now);
        guide.setEstado(GuiaDespacho.ESTADO_EMITIDA);
        guide.setCreatedAt(now);
        GuiaDespacho savedGuide;
        try {
            savedGuide = guiaRepository.saveAndFlush(guide);
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ya existe una guía con el número " + nroGuia + ".");
        }

        List<GuiaDespachoItem> items = new ArrayList<>();
        for (DispatchGuideItemRequest requestedItem : requested) {
            GuiaDespachoItem item = new GuiaDespachoItem();
            item.setGuiaDespacho(savedGuide);
            item.setFacturaComercialItem(lines.get(requestedItem.getFacturaComercialItemId()));
            item.setImpresora(printers.get(requestedItem.getImpresoraId()));
            item.setCreatedAt(now);
            items.add(item);
        }
        List<GuiaDespachoItem> savedItems = guiaItemRepository.saveAll(items);
        guiaItemRepository.flush();

        BillingEvaluationResponse evaluation = facturacionAutomaticaService.evaluar(ordenId);
        Map<Long, FacturaEmitidaItem> billedByGuideItemId = loadBilledMap(ordenId);
        return toResponse(savedGuide, savedItems, billedByGuideItemId, evaluation);
    }

    private Distributor resolveDistributor(FacturaComercial orden, Long requestedDistributorId) {
        if (distributorRepository == null) {
            return null;
        }
        if (requestedDistributorId != null) {
            Distributor dist = distributorRepository.findById(requestedDistributorId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Distributor not found with id: " + requestedDistributorId));
            Long distCompanyId = dist.getBranch() != null && dist.getBranch().getCompany() != null
                    ? dist.getBranch().getCompany().getId()
                    : null;
            Long orderCompanyId = orden.getCompany() != null ? orden.getCompany().getId() : null;
            if (orderCompanyId != null && distCompanyId != null && !orderCompanyId.equals(distCompanyId)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "La distribuidora seleccionada no pertenece a la empresa de la orden.");
            }
            return dist;
        }
        if (orden.getDistributor() != null) {
            return orden.getDistributor();
        }
        if (orden.getCompany() != null && orden.getCompany().getId() != null) {
            List<Distributor> companyDistributors = distributorRepository
                    .findByBranch_Company_Id(orden.getCompany().getId());
            if (companyDistributors != null && companyDistributors.size() == 1) {
                return companyDistributors.get(0);
            }
        }
        return null;
    }

    private String generateNextGuideNumber() {
        long nextSeq = guiaRepository.findTopByOrderByIdDesc()
                .map(g -> g.getId() != null ? g.getId() + 1 : 1L)
                .orElse(1L);
        String candidate = String.format("GD-%04d", nextSeq);
        while (guiaRepository.existsByNroGuiaIgnoreCase(candidate)) {
            nextSeq++;
            candidate = String.format("GD-%04d", nextSeq);
        }
        return candidate;
    }

    private Map<Long, FacturaEmitidaItem> loadBilledMap(Long ordenId) {
        if (facturaEmitidaItemRepository == null) {
            return Map.of();
        }
        Map<Long, FacturaEmitidaItem> map = new HashMap<>();
        List<FacturaEmitidaItem> emitted = facturaEmitidaItemRepository.findByOrdenId(ordenId);
        if (emitted != null) {
            for (FacturaEmitidaItem item : emitted) {
                if (item.getGuiaDespachoItem() != null
                        && item.getGuiaDespachoItem().getId() != null
                        && item.getFacturaEmitida() != null
                        && FacturaEmitida.ESTADO_EMITIDA.equalsIgnoreCase(item.getFacturaEmitida().getEstado())) {
                    map.put(item.getGuiaDespachoItem().getId(), item);
                }
            }
        }
        return map;
    }

    private User resolveCurrentUserOrNull() {
        if (securityScope == null) {
            return null;
        }
        try {
            return securityScope.currentUser();
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private FacturaComercial requireOrden(Long ordenId) {
        return facturaRepository.findById(ordenId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Commercial invoice not found with id: " + ordenId));
    }

    private static DispatchGuideResponse toResponse(
            GuiaDespacho guide,
            List<GuiaDespachoItem> items,
            Map<Long, FacturaEmitidaItem> billedByGuideItemId,
            BillingEvaluationResponse evaluation) {
        Distributor dist = guide.getDistributor();
        String distName = null;
        if (dist != null && dist.getBranch() != null) {
            String companyName = CommercialInvoiceServiceImpl.resolveBranchDisplayName(dist.getBranch());
            String city = trimToNull(dist.getBranch().getCity());
            distName = city != null && companyName != null
                    ? companyName + " (" + city + ")"
                    : (companyName != null ? companyName : city);
        }
        User creator = guide.getCreatedBy();
        return DispatchGuideResponse.builder()
                .id(guide.getId())
                .facturaComercialId(guide.getFacturaComercial() != null ? guide.getFacturaComercial().getId() : null)
                .nroGuia(guide.getNroGuia())
                .fechaDespacho(guide.getFechaDespacho())
                .estado(guide.getEstado())
                .distributorId(dist != null ? dist.getId() : null)
                .distributorName(distName)
                .createdById(creator != null ? creator.getId() : null)
                .createdByName(creator != null ? creator.getName() : null)
                .notas(guide.getNotas())
                .items(items.stream()
                        .map(item -> toItemResponse(item, billedByGuideItemId.get(item.getId())))
                        .toList())
                .facturacion(evaluation)
                .build();
    }

    private static DispatchGuideItemResponse toItemResponse(
            GuiaDespachoItem item,
            FacturaEmitidaItem billedItem) {
        Printer printer = item.getImpresora();
        FacturaComercialItem line = item.getFacturaComercialItem();
        Long modelId = line != null && line.getModel() != null
                ? line.getModel().getId()
                : (printer != null ? printer.getModelId() : null);
        String modelCode = line != null && line.getModel() != null
                ? line.getModel().getModelCode()
                : (printer != null && printer.getModel() != null ? printer.getModel().getModelCode() : null);
        boolean facturada = billedItem != null;
        String numeroFacturaEmitida = billedItem != null && billedItem.getFacturaEmitida() != null
                ? billedItem.getFacturaEmitida().getNumeroFactura()
                : null;

        return DispatchGuideItemResponse.builder()
                .id(item.getId())
                .impresoraId(printer != null ? printer.getId() : null)
                .serialFiscal(printer != null ? printer.getFiscalSerial() : null)
                .modeloId(modelId)
                .modeloCodigo(modelCode)
                .facturaComercialItemId(line != null ? line.getId() : null)
                .precioUnitario(line != null ? line.getPrecioUnitario() : null)
                .printerStatus(printer != null && printer.getStatus() != null ? printer.getStatus().getValue() : null)
                .printerPaid(printer != null ? printer.getPaid() : null)
                .facturada(facturada)
                .numeroFacturaEmitida(numeroFacturaEmitida)
                .build();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
