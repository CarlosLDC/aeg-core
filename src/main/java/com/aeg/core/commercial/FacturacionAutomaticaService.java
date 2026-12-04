package com.aeg.core.commercial;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.aeg.core.commercial.dto.AutomaticBillingRequest;
import com.aeg.core.commercial.dto.AutomaticBillingResponse;
import com.aeg.core.commercial.dto.BillingEvaluationResponse;
import com.aeg.core.printer.PrinterRepository;
import com.aeg.core.servicecenter.ResourceNotFoundException;

@Service
@Transactional
public class FacturacionAutomaticaService {

    private final FacturaComercialRepository facturaRepository;
    private final PagoComercialRepository pagoRepository;
    private final GuiaDespachoItemRepository guiaDespachoItemRepository;
    private final FacturaEmitidaRepository facturaEmitidaRepository;
    private final FacturaEmitidaItemRepository facturaEmitidaItemRepository;
    private final PrinterRepository printerRepository;

    public FacturacionAutomaticaService(
            FacturaComercialRepository facturaRepository,
            PagoComercialRepository pagoRepository,
            GuiaDespachoItemRepository guiaDespachoItemRepository,
            FacturaEmitidaRepository facturaEmitidaRepository,
            FacturaEmitidaItemRepository facturaEmitidaItemRepository,
            PrinterRepository printerRepository) {
        this.facturaRepository = facturaRepository;
        this.pagoRepository = pagoRepository;
        this.guiaDespachoItemRepository = guiaDespachoItemRepository;
        this.facturaEmitidaRepository = facturaEmitidaRepository;
        this.facturaEmitidaItemRepository = facturaEmitidaItemRepository;
        this.printerRepository = printerRepository;
    }

    public BillingEvaluationResponse evaluar(Long ordenId) {
        FacturaComercial orden = facturaRepository.findById(ordenId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Commercial invoice not found with id: " + ordenId));
        if (!orden.isFacturacionAutomatica()) {
            return skipped(ordenId);
        }

        FacturaComercial locked = facturaRepository.findByIdForUpdate(ordenId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Commercial invoice not found with id: " + ordenId));
        if (!locked.isFacturacionAutomatica()) {
            return skipped(ordenId);
        }

        BigDecimal pagado = zero(pagoRepository.sumMontoByFacturaComercialId(locked.getId()));
        BigDecimal facturado = zero(facturaEmitidaRepository.sumTotalEmitidaByOrdenId(locked.getId()));
        BigDecimal saldo = pagado.subtract(facturado);

        List<GuiaDespachoItem> queue = guiaDespachoItemRepository.findPendingByOrdenId(locked.getId());
        List<GuiaDespachoItem> batch = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal restante = saldo;
        for (GuiaDespachoItem item : queue) {
            BigDecimal precio = item.getFacturaComercialItem() == null
                    ? null
                    : item.getFacturaComercialItem().getPrecioUnitario();
            if (precio == null || precio.signum() < 0 || precio.compareTo(restante) > 0) {
                break;
            }
            batch.add(item);
            total = total.add(precio);
            restante = restante.subtract(precio);
        }

        if (batch.isEmpty()) {
            return BillingEvaluationResponse.builder()
                    .facturaComercialId(locked.getId())
                    .facturacionAutomatica(true)
                    .emitida(false)
                    .saldoDisponibleUsd(saldo)
                    .seriales(List.of())
                    .build();
        }

        FacturaEmitida emitida = new FacturaEmitida();
        emitida.setFacturaComercial(locked);
        emitida.setEstado(FacturaEmitida.ESTADO_EMITIDA);
        emitida.setTotal(total);
        emitida.setFechaEmision(OffsetDateTime.now());
        FacturaEmitida saved = facturaEmitidaRepository.save(emitida);

        List<FacturaEmitidaItem> items = new ArrayList<>();
        List<String> seriales = new ArrayList<>();
        for (GuiaDespachoItem guiaItem : batch) {
            FacturaEmitidaItem item = new FacturaEmitidaItem();
            item.setFacturaEmitida(saved);
            item.setGuiaDespachoItem(guiaItem);
            item.setSerialFiscal(guiaItem.getImpresora().getFiscalSerial());
            item.setPrecioUnitario(guiaItem.getFacturaComercialItem().getPrecioUnitario());
            items.add(item);
            seriales.add(item.getSerialFiscal());
        }
        facturaEmitidaItemRepository.saveAll(items);

        return BillingEvaluationResponse.builder()
                .facturaComercialId(locked.getId())
                .facturacionAutomatica(true)
                .emitida(true)
                .saldoDisponibleUsd(restante)
                .facturaEmitidaId(saved.getId())
                .totalUsd(total)
                .seriales(List.copyOf(seriales))
                .build();
    }

    public AutomaticBillingResponse actualizar(Long ordenId, AutomaticBillingRequest request) {
        if (request == null || (request.getEnabled() == null && request.getMontoMinimo() == null)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Indica enabled o montoMinimo.");
        }
        FacturaComercial orden = facturaRepository.findByIdForUpdate(ordenId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Commercial invoice not found with id: " + ordenId));
        if (request.getMontoMinimo() != null) {
            if (request.getMontoMinimo().signum() < 0) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "El monto mínimo no puede ser negativo.");
            }
            orden.setMontoMinimo(request.getMontoMinimo());
        }
        if (request.getEnabled() != null) {
            if (Boolean.TRUE.equals(request.getEnabled())) {
                if (!orden.isFacturacionAutomatica()) {
                    if (trimToNull(orden.getNumeroFactura()) != null) {
                        throw new ResponseStatusException(
                                HttpStatus.CONFLICT,
                                "No se puede activar la facturación automática porque la orden ya tiene número de factura.");
                    }
                    if (printerRepository.countByFacturaComercial_Id(ordenId) > 0) {
                        throw new ResponseStatusException(
                                HttpStatus.CONFLICT,
                                "No se puede activar la facturación automática porque la orden ya tiene impresoras vinculadas.");
                    }
                    orden.setFacturacionAutomatica(true);
                }
            } else {
                orden.setFacturacionAutomatica(false);
            }
        }
        facturaRepository.save(orden);
        return AutomaticBillingResponse.builder()
                .facturaComercialId(orden.getId())
                .facturacionAutomatica(orden.isFacturacionAutomatica())
                .montoMinimo(orden.getMontoMinimo())
                .build();
    }

    private static BillingEvaluationResponse skipped(Long ordenId) {
        return BillingEvaluationResponse.builder()
                .facturaComercialId(ordenId)
                .facturacionAutomatica(false)
                .emitida(false)
                .seriales(List.of())
                .build();
    }

    private static BigDecimal zero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
