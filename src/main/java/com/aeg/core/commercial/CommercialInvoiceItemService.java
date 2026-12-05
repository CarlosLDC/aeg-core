package com.aeg.core.commercial;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.aeg.core.commercial.dto.CommercialInvoiceItemRequest;
import com.aeg.core.commercial.dto.CommercialInvoiceItemResponse;
import com.aeg.core.printermodel.PrinterModel;
import com.aeg.core.printermodel.PrinterModelRepository;
import com.aeg.core.servicecenter.ResourceNotFoundException;

@Service
@Transactional
public class CommercialInvoiceItemService {

    private final FacturaComercialRepository facturaRepository;
    private final FacturaComercialItemRepository itemRepository;
    private final PrinterModelRepository printerModelRepository;
    private final GuiaDespachoItemRepository guiaItemRepository;
    private final PagoComercialRepository pagoRepository;

    public CommercialInvoiceItemService(
            FacturaComercialRepository facturaRepository,
            FacturaComercialItemRepository itemRepository,
            PrinterModelRepository printerModelRepository) {
        this(facturaRepository, itemRepository, printerModelRepository, null, null);
    }

    @Autowired
    public CommercialInvoiceItemService(
            FacturaComercialRepository facturaRepository,
            FacturaComercialItemRepository itemRepository,
            PrinterModelRepository printerModelRepository,
            GuiaDespachoItemRepository guiaItemRepository,
            PagoComercialRepository pagoRepository) {
        this.facturaRepository = facturaRepository;
        this.itemRepository = itemRepository;
        this.printerModelRepository = printerModelRepository;
        this.guiaItemRepository = guiaItemRepository;
        this.pagoRepository = pagoRepository;
    }

    @Transactional(readOnly = true)
    public List<CommercialInvoiceItemResponse> list(Long ordenId) {
        requireOrden(ordenId);
        Map<Long, Long> dispatchedByLine = loadDispatchedByLine(ordenId);
        return itemRepository.findByFacturaComercialIdWithModel(ordenId).stream()
                .map(item -> toResponse(item, dispatchedByLine.getOrDefault(item.getId(), 0L)))
                .toList();
    }

    public CommercialInvoiceItemResponse create(Long ordenId, CommercialInvoiceItemRequest request) {
        FacturaComercial orden = requireOrden(ordenId);
        if (request.getCantidad() == null || request.getCantidad() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La cantidad debe ser mayor a cero.");
        }
        if (request.getPrecioUnitario() == null || request.getPrecioUnitario().signum() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El precio unitario no puede ser negativo.");
        }
        PrinterModel model = printerModelRepository.findById(request.getModeloId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Printer model not found with id: " + request.getModeloId()));

        FacturaComercialItem item = new FacturaComercialItem();
        item.setFacturaComercial(orden);
        item.setModel(model);
        item.setCantidad(request.getCantidad());
        item.setPrecioUnitario(request.getPrecioUnitario());
        item.setCreatedAt(OffsetDateTime.now());
        FacturaComercialItem saved = itemRepository.save(item);
        itemRepository.flush();
        recalculateOrderTotalAndStatus(orden);
        return toResponse(saved, 0L);
    }

    public void delete(Long ordenId, Long itemId) {
        FacturaComercial orden = requireOrden(ordenId);
        FacturaComercialItem item = itemRepository.findById(itemId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Commercial invoice item not found with id: " + itemId));
        if (item.getFacturaComercial() == null || !ordenId.equals(item.getFacturaComercial().getId())) {
            throw new ResourceNotFoundException("Commercial invoice item not found with id: " + itemId);
        }
        if (guiaItemRepository != null && guiaItemRepository.countByFacturaComercialItem_Id(itemId) > 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "No se puede eliminar esta línea porque ya tiene seriales despachados en una guía.");
        }
        itemRepository.delete(item);
        itemRepository.flush();
        recalculateOrderTotalAndStatus(orden);
    }

    private void recalculateOrderTotalAndStatus(FacturaComercial orden) {
        List<FacturaComercialItem> allItems = itemRepository.findByFacturaComercialIdWithModel(orden.getId());
        if (allItems == null || allItems.isEmpty()) {
            orden.setMontoTotal(BigDecimal.ZERO);
        } else {
            BigDecimal total = allItems.stream()
                    .map(i -> i.getPrecioUnitario().multiply(BigDecimal.valueOf(i.getCantidad())))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            orden.setMontoTotal(total);
        }
        if (pagoRepository != null) {
            BigDecimal paid = pagoRepository.sumMontoByFacturaComercialId(orden.getId());
            CommercialInvoiceServiceImpl.syncCollectionStatusFromTotals(orden, paid);
        }
        facturaRepository.save(orden);
    }

    private Map<Long, Long> loadDispatchedByLine(Long ordenId) {
        if (guiaItemRepository == null) {
            return Map.of();
        }
        Map<Long, Long> map = new HashMap<>();
        List<Object[]> rows = guiaItemRepository.countDispatchedByLineForOrdenId(ordenId);
        if (rows != null) {
            for (Object[] row : rows) {
                if (row != null && row.length >= 2 && row[0] instanceof Number lineId && row[1] instanceof Number count) {
                    map.put(lineId.longValue(), count.longValue());
                }
            }
        }
        return map;
    }

    private FacturaComercial requireOrden(Long ordenId) {
        return facturaRepository.findById(ordenId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Commercial invoice not found with id: " + ordenId));
    }

    private static CommercialInvoiceItemResponse toResponse(FacturaComercialItem item, long dispatched) {
        PrinterModel model = item.getModel();
        long pending = Math.max(0L, item.getCantidad() - dispatched);
        return CommercialInvoiceItemResponse.builder()
                .id(item.getId())
                .facturaComercialId(item.getFacturaComercial() != null ? item.getFacturaComercial().getId() : null)
                .modeloId(model != null ? model.getId() : null)
                .modeloCodigo(model != null ? model.getModelCode() : null)
                .cantidad(item.getCantidad())
                .precioUnitario(item.getPrecioUnitario())
                .unidadesDespachadas(dispatched)
                .unidadesPendientes(pending)
                .createdAt(item.getCreatedAt())
                .build();
    }
}
