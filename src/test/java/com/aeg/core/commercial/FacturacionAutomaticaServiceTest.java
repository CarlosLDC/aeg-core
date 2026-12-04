package com.aeg.core.commercial;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.aeg.core.commercial.dto.BillingEvaluationResponse;
import com.aeg.core.printer.Printer;
import com.aeg.core.printer.PrinterRepository;

class FacturacionAutomaticaServiceTest {

    private FacturaComercialRepository facturaRepository;
    private PagoComercialRepository pagoRepository;
    private GuiaDespachoItemRepository guiaDespachoItemRepository;
    private FacturaEmitidaRepository facturaEmitidaRepository;
    private FacturaEmitidaItemRepository facturaEmitidaItemRepository;
    private FacturacionAutomaticaService service;

    private FacturaComercial orden;
    private final List<PagoComercial> payments = new ArrayList<>();
    private final List<FacturaEmitida> emitted = new ArrayList<>();
    private final List<FacturaEmitidaItem> emittedItems = new ArrayList<>();
    private final List<GuiaDespachoItem> queue = new ArrayList<>();

    @BeforeEach
    void setUp() {
        facturaRepository = mock(FacturaComercialRepository.class);
        pagoRepository = mock(PagoComercialRepository.class);
        guiaDespachoItemRepository = mock(GuiaDespachoItemRepository.class);
        facturaEmitidaRepository = mock(FacturaEmitidaRepository.class);
        facturaEmitidaItemRepository = mock(FacturaEmitidaItemRepository.class);
        PrinterRepository printerRepository = mock(PrinterRepository.class);

        orden = new FacturaComercial();
        setId(orden, 1L);
        orden.setFacturacionAutomatica(true);
        orden.setMontoTotal(new BigDecimal("2000.00"));

        queue.clear();
        queue.add(guideItem(1L, "S1"));
        queue.add(guideItem(2L, "S2"));
        queue.add(guideItem(3L, "S3"));
        queue.add(guideItem(4L, "S4"));
        payments.clear();
        emitted.clear();
        emittedItems.clear();

        when(facturaRepository.findById(1L)).thenReturn(Optional.of(orden));
        when(facturaRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(orden));
        when(pagoRepository.sumMontoByFacturaComercialId(1L)).thenAnswer(invocation ->
                payments.stream()
                        .map(PagoComercial::getMonto)
                        .reduce(BigDecimal.ZERO, BigDecimal::add));
        when(facturaEmitidaRepository.sumTotalEmitidaByOrdenId(1L)).thenAnswer(invocation ->
                emitted.stream()
                        .filter(factura -> FacturaEmitida.ESTADO_EMITIDA.equals(factura.getEstado()))
                        .map(FacturaEmitida::getTotal)
                        .reduce(BigDecimal.ZERO, BigDecimal::add));
        when(guiaDespachoItemRepository.findPendingByOrdenId(1L)).thenAnswer(invocation -> {
            Set<Long> invoicedIds = emittedItems.stream()
                    .map(item -> item.getGuiaDespachoItem().getId())
                    .collect(Collectors.toSet());
            return queue.stream()
                    .filter(item -> !invoicedIds.contains(item.getId()))
                    .sorted(Comparator.comparing(GuiaDespachoItem::getId))
                    .toList();
        });
        AtomicLong emittedIds = new AtomicLong(100);
        when(facturaEmitidaRepository.save(any(FacturaEmitida.class))).thenAnswer(invocation -> {
            FacturaEmitida factura = invocation.getArgument(0);
            factura.setId(emittedIds.incrementAndGet());
            emitted.add(factura);
            return factura;
        });
        when(facturaEmitidaItemRepository.saveAll(any())).thenAnswer(invocation -> {
            Iterable<FacturaEmitidaItem> items = invocation.getArgument(0);
            List<FacturaEmitidaItem> saved = new ArrayList<>();
            items.forEach(saved::add);
            emittedItems.addAll(saved);
            return saved;
        });

        service = new FacturacionAutomaticaService(
                facturaRepository,
                pagoRepository,
                guiaDespachoItemRepository,
                facturaEmitidaRepository,
                facturaEmitidaItemRepository,
                printerRepository);
    }

    @Test
    void creditExample_emitsFifoPrefixAndSecondCallDoesNotRepeat() {
        payments.add(payment("600.00"));
        BillingEvaluationResponse first = service.evaluar(1L);
        assertThat(first.isEmitida()).isTrue();
        assertThat(first.getSeriales()).containsExactly("S1");
        assertThat(first.getTotalUsd()).isEqualByComparingTo("500.00");
        assertThat(first.getSaldoDisponibleUsd()).isEqualByComparingTo("100.00");

        BillingEvaluationResponse repeated = service.evaluar(1L);
        assertThat(repeated.isEmitida()).isFalse();
        assertThat(repeated.getSaldoDisponibleUsd()).isEqualByComparingTo("100.00");
        assertThat(emitted).hasSize(1);

        payments.add(payment("200.00"));
        BillingEvaluationResponse second = service.evaluar(1L);
        assertThat(second.isEmitida()).isFalse();
        assertThat(second.getSeriales()).isEmpty();
        assertThat(second.getSaldoDisponibleUsd()).isEqualByComparingTo("300.00");

        payments.add(payment("700.00"));
        BillingEvaluationResponse third = service.evaluar(1L);
        assertThat(third.isEmitida()).isTrue();
        assertThat(third.getSeriales()).containsExactly("S2", "S3");
        assertThat(third.getTotalUsd()).isEqualByComparingTo("1000.00");
        assertThat(third.getSaldoDisponibleUsd()).isEqualByComparingTo("0.00");

        payments.add(payment("500.00"));
        BillingEvaluationResponse fourth = service.evaluar(1L);
        assertThat(fourth.isEmitida()).isTrue();
        assertThat(fourth.getSeriales()).containsExactly("S4");
        assertThat(fourth.getTotalUsd()).isEqualByComparingTo("500.00");
        assertThat(fourth.getSaldoDisponibleUsd()).isEqualByComparingTo("0.00");
        assertThat(emitted).hasSize(3);
        assertThat(emittedItems).extracting(FacturaEmitidaItem::getSerialFiscal)
                .containsExactly("S1", "S2", "S3", "S4");
    }

    @Test
    void evaluar_doesNothingWhenAutomaticBillingIsOff() {
        orden.setFacturacionAutomatica(false);
        payments.add(payment("2000.00"));

        BillingEvaluationResponse result = service.evaluar(1L);

        assertThat(result.isFacturacionAutomatica()).isFalse();
        assertThat(result.isEmitida()).isFalse();
        assertThat(result.getSeriales()).isEmpty();
        verify(facturaEmitidaRepository, never()).save(any());
        verify(guiaDespachoItemRepository, never()).findPendingByOrdenId(any());
        verify(facturaRepository, never()).findByIdForUpdate(any());
    }

    private GuiaDespachoItem guideItem(Long id, String serial) {
        FacturaComercialItem line = new FacturaComercialItem();
        line.setId(id);
        line.setPrecioUnitario(new BigDecimal("500.00"));
        line.setCantidad(1);

        Printer printer = new Printer();
        printer.setId(id);
        printer.setFiscalSerial(serial);

        GuiaDespacho guide = new GuiaDespacho();
        guide.setId(1L);
        guide.setFacturaComercial(orden);

        GuiaDespachoItem item = new GuiaDespachoItem();
        item.setId(id);
        item.setGuiaDespacho(guide);
        item.setFacturaComercialItem(line);
        item.setImpresora(printer);
        return item;
    }

    private static PagoComercial payment(String amount) {
        PagoComercial payment = new PagoComercial();
        payment.setMonto(new BigDecimal(amount));
        return payment;
    }

    private static void setId(Object target, Long id) {
        try {
            var field = target.getClass().getDeclaredField("id");
            field.setAccessible(true);
            field.set(target, id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
