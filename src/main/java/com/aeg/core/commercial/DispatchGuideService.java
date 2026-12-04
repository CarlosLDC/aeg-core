package com.aeg.core.commercial;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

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
import com.aeg.core.printer.Printer;
import com.aeg.core.printer.PrinterRepository;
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

    public DispatchGuideService(
            FacturaComercialRepository facturaRepository,
            FacturaComercialItemRepository itemRepository,
            GuiaDespachoRepository guiaRepository,
            GuiaDespachoItemRepository guiaItemRepository,
            PrinterRepository printerRepository,
            PagoComercialRepository pagoRepository,
            FacturacionAutomaticaService facturacionAutomaticaService) {
        this.facturaRepository = facturaRepository;
        this.itemRepository = itemRepository;
        this.guiaRepository = guiaRepository;
        this.guiaItemRepository = guiaItemRepository;
        this.printerRepository = printerRepository;
        this.pagoRepository = pagoRepository;
        this.facturacionAutomaticaService = facturacionAutomaticaService;
    }

    @Transactional(readOnly = true)
    public List<DispatchGuideResponse> list(Long ordenId) {
        requireOrden(ordenId);
        List<GuiaDespacho> guides = guiaRepository.findByFacturaComercial_IdOrderByIdAsc(ordenId);
        Map<Long, List<GuiaDespachoItem>> itemsByGuide = guiaItemRepository.findByOrdenId(ordenId).stream()
                .collect(Collectors.groupingBy(item -> item.getGuiaDespacho().getId()));
        return guides.stream()
                .map(guide -> toResponse(guide, itemsByGuide.getOrDefault(guide.getId(), List.of()), null))
                .toList();
    }

    public DispatchGuideResponse create(Long ordenId, DispatchGuideRequest request) {
        FacturaComercial orden = facturaRepository.findByIdForUpdate(ordenId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Commercial invoice not found with id: " + ordenId));
        String nroGuia = trimToNull(request.getNroGuia());
        if (nroGuia == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El número de guía es obligatorio.");
        }
        if (guiaRepository.existsByNroGuiaIgnoreCase(nroGuia)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ya existe una guía con el número " + nroGuia + ".");
        }
        List<DispatchGuideItemRequest> requested = request.getItems() == null ? List.of() : request.getItems();
        if (requested.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La guía debe incluir al menos una impresora.");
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
            if (printer.getFacturaComercialId() == null || !ordenId.equals(printer.getFacturaComercialId())) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "La impresora " + printer.getFiscalSerial() + " no está asignada a esta orden.");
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

        if (orden.getMontoMinimo() != null) {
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

        OffsetDateTime now = OffsetDateTime.now();
        GuiaDespacho guide = new GuiaDespacho();
        guide.setNroGuia(nroGuia);
        guide.setFacturaComercial(orden);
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
        return toResponse(savedGuide, savedItems, evaluation);
    }

    private FacturaComercial requireOrden(Long ordenId) {
        return facturaRepository.findById(ordenId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Commercial invoice not found with id: " + ordenId));
    }

    private static DispatchGuideResponse toResponse(
            GuiaDespacho guide,
            List<GuiaDespachoItem> items,
            BillingEvaluationResponse evaluation) {
        return DispatchGuideResponse.builder()
                .id(guide.getId())
                .facturaComercialId(guide.getFacturaComercial() != null ? guide.getFacturaComercial().getId() : null)
                .nroGuia(guide.getNroGuia())
                .fechaDespacho(guide.getFechaDespacho())
                .estado(guide.getEstado())
                .items(items.stream().map(DispatchGuideService::toItemResponse).toList())
                .facturacion(evaluation)
                .build();
    }

    private static DispatchGuideItemResponse toItemResponse(GuiaDespachoItem item) {
        Printer printer = item.getImpresora();
        FacturaComercialItem line = item.getFacturaComercialItem();
        return DispatchGuideItemResponse.builder()
                .id(item.getId())
                .impresoraId(printer != null ? printer.getId() : null)
                .serialFiscal(printer != null ? printer.getFiscalSerial() : null)
                .facturaComercialItemId(line != null ? line.getId() : null)
                .precioUnitario(line != null ? line.getPrecioUnitario() : null)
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
