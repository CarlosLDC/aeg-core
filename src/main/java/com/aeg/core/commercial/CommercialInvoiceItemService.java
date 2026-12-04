package com.aeg.core.commercial;

import java.time.OffsetDateTime;
import java.util.List;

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

    public CommercialInvoiceItemService(
            FacturaComercialRepository facturaRepository,
            FacturaComercialItemRepository itemRepository,
            PrinterModelRepository printerModelRepository) {
        this.facturaRepository = facturaRepository;
        this.itemRepository = itemRepository;
        this.printerModelRepository = printerModelRepository;
    }

    @Transactional(readOnly = true)
    public List<CommercialInvoiceItemResponse> list(Long ordenId) {
        requireOrden(ordenId);
        return itemRepository.findByFacturaComercialIdWithModel(ordenId).stream()
                .map(CommercialInvoiceItemService::toResponse)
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
        return toResponse(itemRepository.save(item));
    }

    private FacturaComercial requireOrden(Long ordenId) {
        return facturaRepository.findById(ordenId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Commercial invoice not found with id: " + ordenId));
    }

    private static CommercialInvoiceItemResponse toResponse(FacturaComercialItem item) {
        PrinterModel model = item.getModel();
        return CommercialInvoiceItemResponse.builder()
                .id(item.getId())
                .facturaComercialId(item.getFacturaComercial() != null ? item.getFacturaComercial().getId() : null)
                .modeloId(model != null ? model.getId() : null)
                .modeloCodigo(model != null ? model.getModelCode() : null)
                .cantidad(item.getCantidad())
                .precioUnitario(item.getPrecioUnitario())
                .createdAt(item.getCreatedAt())
                .build();
    }
}
