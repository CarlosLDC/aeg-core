package com.aeg.core.commercial;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.aeg.core.commercial.dto.EmittedInvoiceItemResponse;
import com.aeg.core.commercial.dto.EmittedInvoiceNumberRequest;
import com.aeg.core.commercial.dto.EmittedInvoiceResponse;
import com.aeg.core.security.SecurityScopeService;
import com.aeg.core.security.User;
import com.aeg.core.servicecenter.ResourceNotFoundException;

@Service
@Transactional
public class EmittedInvoiceService {

    private final FacturaComercialRepository facturaRepository;
    private final FacturaEmitidaRepository facturaEmitidaRepository;
    private final FacturaEmitidaItemRepository facturaEmitidaItemRepository;
    private final SecurityScopeService securityScope;

    public EmittedInvoiceService(
            FacturaComercialRepository facturaRepository,
            FacturaEmitidaRepository facturaEmitidaRepository,
            FacturaEmitidaItemRepository facturaEmitidaItemRepository) {
        this(facturaRepository, facturaEmitidaRepository, facturaEmitidaItemRepository, null);
    }

    @Autowired
    public EmittedInvoiceService(
            FacturaComercialRepository facturaRepository,
            FacturaEmitidaRepository facturaEmitidaRepository,
            FacturaEmitidaItemRepository facturaEmitidaItemRepository,
            SecurityScopeService securityScope) {
        this.facturaRepository = facturaRepository;
        this.facturaEmitidaRepository = facturaEmitidaRepository;
        this.facturaEmitidaItemRepository = facturaEmitidaItemRepository;
        this.securityScope = securityScope;
    }

    @Transactional(readOnly = true)
    public List<EmittedInvoiceResponse> list(Long ordenId) {
        if (!facturaRepository.existsById(ordenId)) {
            throw new ResourceNotFoundException("Commercial invoice not found with id: " + ordenId);
        }
        List<FacturaEmitida> invoices = facturaEmitidaRepository.findByFacturaComercial_IdOrderByIdAsc(ordenId);
        Map<Long, List<FacturaEmitidaItem>> itemsByInvoice = new LinkedHashMap<>();
        for (FacturaEmitidaItem item : facturaEmitidaItemRepository.findByOrdenId(ordenId)) {
            Long invoiceId = item.getFacturaEmitida().getId();
            itemsByInvoice.computeIfAbsent(invoiceId, ignored -> new ArrayList<>()).add(item);
        }
        return invoices.stream()
                .map(invoice -> toResponse(invoice, itemsByInvoice.getOrDefault(invoice.getId(), List.of())))
                .toList();
    }

    public EmittedInvoiceResponse updateNumbers(Long ordenId, Long emittedId, EmittedInvoiceNumberRequest request) {
        if (request == null
                || (request.getNumeroFactura() == null
                && request.getNroControl() == null
                && request.getTasaBcv() == null)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Indica numeroFactura, nroControl o tasaBcv.");
        }
        FacturaEmitida factura = facturaEmitidaRepository.findById(emittedId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Emitted invoice not found with id: " + emittedId));
        if (factura.getFacturaComercial() == null || !ordenId.equals(factura.getFacturaComercial().getId())) {
            throw new ResourceNotFoundException("Emitted invoice not found with id: " + emittedId);
        }
        if (FacturaEmitida.ESTADO_ANULADA.equalsIgnoreCase(factura.getEstado())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "No se puede numerar una factura anulada.");
        }

        if (request.getNumeroFactura() != null) {
            String numero = trimToNull(request.getNumeroFactura());
            if (numero != null) {
                if (facturaRepository.existsByNumeroFacturaIgnoreCase(numero)
                        || facturaEmitidaRepository.existsByNumeroFacturaIgnoreCaseAndIdNot(numero, factura.getId())) {
                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "Ya existe una factura con el número " + numero + ".");
                }
            }
            factura.setNumeroFactura(numero);
        }
        if (request.getNroControl() != null) {
            String nroControl = trimToNull(request.getNroControl());
            if (nroControl != null
                    && facturaEmitidaRepository.existsByNroControlIgnoreCaseAndIdNot(nroControl, factura.getId())) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Ya existe una factura con el número de control " + nroControl + ".");
            }
            factura.setNroControl(nroControl);
        }
        if (request.getTasaBcv() != null) {
            if (request.getTasaBcv().compareTo(BigDecimal.ZERO) <= 0) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "La tasa BCV debe ser mayor a cero.");
            }
            factura.setTasaBcv(request.getTasaBcv());
        }

        if (trimToNull(factura.getNumeroFactura()) != null || trimToNull(factura.getNroControl()) != null) {
            factura.setNumberedBy(resolveCurrentUserOrNull());
            factura.setNumberedAt(OffsetDateTime.now());
        }

        try {
            FacturaEmitida saved = facturaEmitidaRepository.saveAndFlush(factura);
            List<FacturaEmitidaItem> items = facturaEmitidaItemRepository.findByOrdenId(ordenId).stream()
                    .filter(item -> saved.getId().equals(item.getFacturaEmitida().getId()))
                    .toList();
            return toResponse(saved, items);
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "El número de factura o de control ya existe.");
        }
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

    private static EmittedInvoiceResponse toResponse(FacturaEmitida factura, List<FacturaEmitidaItem> items) {
        User numberedBy = factura.getNumberedBy();
        return EmittedInvoiceResponse.builder()
                .id(factura.getId())
                .facturaComercialId(factura.getFacturaComercial() != null ? factura.getFacturaComercial().getId() : null)
                .numeroFactura(factura.getNumeroFactura())
                .nroControl(factura.getNroControl())
                .totalUsd(factura.getTotal())
                .tasaBcv(factura.getTasaBcv())
                .estado(factura.getEstado())
                .fechaEmision(factura.getFechaEmision())
                .numberedById(numberedBy != null ? numberedBy.getId() : null)
                .numberedByName(numberedBy != null ? numberedBy.getName() : null)
                .numberedAt(factura.getNumberedAt())
                .items(items.stream().map(EmittedInvoiceService::toItemResponse).toList())
                .build();
    }

    private static EmittedInvoiceItemResponse toItemResponse(FacturaEmitidaItem item) {
        return EmittedInvoiceItemResponse.builder()
                .id(item.getId())
                .guiaDespachoItemId(item.getGuiaDespachoItem() != null ? item.getGuiaDespachoItem().getId() : null)
                .serialFiscal(item.getSerialFiscal())
                .precioUnitario(item.getPrecioUnitario())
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
