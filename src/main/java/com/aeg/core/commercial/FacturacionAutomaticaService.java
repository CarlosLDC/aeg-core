package com.aeg.core.commercial;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.aeg.core.commercial.dto.AutomaticBillingRequest;
import com.aeg.core.commercial.dto.AutomaticBillingResponse;
import com.aeg.core.commercial.dto.BillingEvaluationResponse;
import com.aeg.core.printer.Printer;
import com.aeg.core.printer.PrinterRepository;
import com.aeg.core.printer.PrinterStatus;
import com.aeg.core.servicecenter.ResourceNotFoundException;

@Service
@Transactional
public class FacturacionAutomaticaService {

    public static final String ESTRATEGIA_FIFO = "FIFO";
    public static final String ESTRATEGIA_GREEDY = "GREEDY";
    private static final Set<String> ALLOWED_STRATEGIES = Set.of(ESTRATEGIA_FIFO, ESTRATEGIA_GREEDY);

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
        if (queue == null || queue.isEmpty() || saldo.signum() < 0) {
            return BillingEvaluationResponse.builder()
                    .facturaComercialId(locked.getId())
                    .facturacionAutomatica(true)
                    .emitida(false)
                    .saldoDisponibleUsd(saldo.max(BigDecimal.ZERO))
                    .seriales(List.of())
                    .build();
        }

        String estrategia = normalizeStrategyOrDefault(locked.getEstrategiaFacturacion());
        List<GuiaDespachoItem> batch = selectBatch(queue, saldo, estrategia);

        if (batch.isEmpty()) {
            return BillingEvaluationResponse.builder()
                    .facturaComercialId(locked.getId())
                    .facturacionAutomatica(true)
                    .emitida(false)
                    .saldoDisponibleUsd(saldo)
                    .seriales(List.of())
                    .build();
        }

        BigDecimal total = BigDecimal.ZERO;
        for (GuiaDespachoItem guiaItem : batch) {
            total = total.add(guiaItem.getFacturaComercialItem().getPrecioUnitario());
        }
        BigDecimal restante = saldo.subtract(total);

        FacturaEmitida emitida = new FacturaEmitida();
        emitida.setFacturaComercial(locked);
        emitida.setEstado(FacturaEmitida.ESTADO_EMITIDA);
        emitida.setTotal(total);
        emitida.setFechaEmision(OffsetDateTime.now());
        FacturaEmitida saved = facturaEmitidaRepository.save(emitida);

        List<FacturaEmitidaItem> items = new ArrayList<>(batch.size());
        List<String> seriales = new ArrayList<>(batch.size());
        List<Printer> printersToPromote = new ArrayList<>(batch.size());

        for (GuiaDespachoItem guiaItem : batch) {
            Printer printer = guiaItem.getImpresora();
            FacturaEmitidaItem item = new FacturaEmitidaItem();
            item.setFacturaEmitida(saved);
            item.setGuiaDespachoItem(guiaItem);
            item.setSerialFiscal(printer.getFiscalSerial());
            item.setPrecioUnitario(guiaItem.getFacturaComercialItem().getPrecioUnitario());
            items.add(item);
            seriales.add(item.getSerialFiscal());

            if (promoteBilledPrinter(printer)) {
                printersToPromote.add(printer);
            }
        }
        facturaEmitidaItemRepository.saveAll(items);
        if (!printersToPromote.isEmpty() && printerRepository != null) {
            printerRepository.saveAll(printersToPromote);
        }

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

    /**
     * Selecciona qué seriales pendientes cubren el saldo disponible según la estrategia configurada:
     * - FIFO: respeta estrictamente el orden de despacho; el primero que excede el saldo detiene la evaluación.
     * - GREEDY: ordena por precio descendente (desempatando por orden de despacho) y toma cada serial que quepa
     *   en el saldo restante para maximizar los seriales facturados sin bloqueos por cabeza de cola.
     */
    static List<GuiaDespachoItem> selectBatch(
            List<GuiaDespachoItem> queue,
            BigDecimal saldo,
            String estrategia) {
        List<GuiaDespachoItem> batch = new ArrayList<>();
        BigDecimal restante = saldo;

        if (ESTRATEGIA_GREEDY.equalsIgnoreCase(estrategia)) {
            List<GuiaDespachoItem> candidates = new ArrayList<>(queue);
            candidates.sort(Comparator
                    .comparing((GuiaDespachoItem item) -> priceOf(item),
                            Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(GuiaDespachoItem::getId, Comparator.nullsLast(Comparator.naturalOrder())));

            for (GuiaDespachoItem item : candidates) {
                BigDecimal precio = priceOf(item);
                if (precio == null || precio.signum() < 0) {
                    continue;
                }
                if (precio.compareTo(restante) <= 0) {
                    batch.add(item);
                    restante = restante.subtract(precio);
                }
            }
            // Mantiene el orden natural de despacho en el documento emitido.
            batch.sort(Comparator.comparing(GuiaDespachoItem::getId, Comparator.nullsLast(Comparator.naturalOrder())));
            return batch;
        }

        for (GuiaDespachoItem item : queue) {
            BigDecimal precio = priceOf(item);
            if (precio == null || precio.signum() < 0 || precio.compareTo(restante) > 0) {
                break;
            }
            batch.add(item);
            restante = restante.subtract(precio);
        }
        return batch;
    }

    /**
     * Al facturarse un serial físico por pago cubierto:
     * - Si estaba en consignación (sin cliente final), pasa a ASIGNADA y pagada.
     * - Si estaba a crédito, pasa a ENAJENADA y pagada.
     * - Si estaba en otro estado no pagado, marca paid = true.
     */
    static boolean promoteBilledPrinter(Printer printer) {
        if (printer == null) {
            return false;
        }
        boolean changed = false;
        if (printer.getStatus() == PrinterStatus.EN_CONSIGNACION && printer.getClient() == null) {
            printer.setStatus(PrinterStatus.ASIGNADA);
            changed = true;
        } else if (printer.getStatus() == PrinterStatus.A_CREDITO) {
            printer.setStatus(PrinterStatus.ENAJENADA);
            changed = true;
        }
        if (!Boolean.TRUE.equals(printer.getPaid())) {
            printer.setPaid(Boolean.TRUE);
            changed = true;
        }
        return changed;
    }

    public AutomaticBillingResponse actualizar(Long ordenId, AutomaticBillingRequest request) {
        if (request == null
                || (request.getEnabled() == null
                && request.getMontoMinimo() == null
                && request.getUnidadesMinimas() == null
                && request.getEstrategiaFacturacion() == null)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Indica al menos un parámetro de facturación a actualizar.");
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
        if (request.getUnidadesMinimas() != null) {
            if (request.getUnidadesMinimas() < 0) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Las unidades mínimas no pueden ser negativas.");
            }
            orden.setUnidadesMinimas(request.getUnidadesMinimas());
        }
        if (request.getEstrategiaFacturacion() != null) {
            orden.setEstrategiaFacturacion(normalizeRequiredStrategy(request.getEstrategiaFacturacion()));
        }
        if (request.getEnabled() != null) {
            if (Boolean.TRUE.equals(request.getEnabled())) {
                if (!orden.isFacturacionAutomatica()) {
                    if (trimToNull(orden.getNumeroFactura()) != null) {
                        throw new ResponseStatusException(
                                HttpStatus.CONFLICT,
                                "No se puede activar la facturación automática porque la orden ya tiene número de factura.");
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
                .unidadesMinimas(orden.getUnidadesMinimas())
                .estrategiaFacturacion(normalizeStrategyOrDefault(orden.getEstrategiaFacturacion()))
                .build();
    }

    public static String normalizeRequiredStrategy(String value) {
        if (value == null || value.isBlank()) {
            return ESTRATEGIA_FIFO;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_STRATEGIES.contains(normalized)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Estrategia de facturación inválida. Usa FIFO o GREEDY.");
        }
        return normalized;
    }

    public static String normalizeStrategyOrDefault(String value) {
        if (value == null || value.isBlank()) {
            return ESTRATEGIA_FIFO;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        return ALLOWED_STRATEGIES.contains(normalized) ? normalized : ESTRATEGIA_FIFO;
    }

    private static BigDecimal priceOf(GuiaDespachoItem item) {
        return item == null || item.getFacturaComercialItem() == null
                ? null
                : item.getFacturaComercialItem().getPrecioUnitario();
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
