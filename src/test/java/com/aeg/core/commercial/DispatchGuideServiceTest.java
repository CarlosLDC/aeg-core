package com.aeg.core.commercial;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.aeg.core.branch.Branch;
import com.aeg.core.commercial.dto.BillingEvaluationResponse;
import com.aeg.core.commercial.dto.DispatchGuideItemRequest;
import com.aeg.core.commercial.dto.DispatchGuideRequest;
import com.aeg.core.commercial.dto.DispatchGuideResponse;
import com.aeg.core.company.Company;
import com.aeg.core.distributor.Distributor;
import com.aeg.core.distributor.DistributorRepository;
import com.aeg.core.printer.Printer;
import com.aeg.core.printer.PrinterRepository;
import com.aeg.core.printer.PrinterStatus;
import com.aeg.core.printermodel.PrinterModel;
import com.aeg.core.security.Role;
import com.aeg.core.security.SecurityScopeService;
import com.aeg.core.security.User;

class DispatchGuideServiceTest {

    private FacturaComercialRepository facturaRepository;
    private FacturaComercialItemRepository itemRepository;
    private GuiaDespachoRepository guiaRepository;
    private GuiaDespachoItemRepository guiaItemRepository;
    private PrinterRepository printerRepository;
    private PagoComercialRepository pagoRepository;
    private FacturacionAutomaticaService facturacionAutomaticaService;
    private FacturaEmitidaItemRepository facturaEmitidaItemRepository;
    private DistributorRepository distributorRepository;
    private SecurityScopeService securityScope;
    private DispatchGuideService service;

    private FacturaComercial orden;
    private FacturaComercialItem line;
    private PrinterModel model;
    private Distributor distributor;

    @BeforeEach
    void setUp() {
        facturaRepository = mock(FacturaComercialRepository.class);
        itemRepository = mock(FacturaComercialItemRepository.class);
        guiaRepository = mock(GuiaDespachoRepository.class);
        guiaItemRepository = mock(GuiaDespachoItemRepository.class);
        printerRepository = mock(PrinterRepository.class);
        pagoRepository = mock(PagoComercialRepository.class);
        facturacionAutomaticaService = mock(FacturacionAutomaticaService.class);
        facturaEmitidaItemRepository = mock(FacturaEmitidaItemRepository.class);
        distributorRepository = mock(DistributorRepository.class);
        securityScope = mock(SecurityScopeService.class);

        Company company = new Company();
        company.setId(10L);
        company.setBusinessName("Distribuidora Demo C.A.");

        Branch branch = new Branch();
        branch.setId(20L);
        branch.setCompany(company);
        branch.setCity("Caracas");

        distributor = new Distributor();
        distributor.setId(30L);
        distributor.setBranch(branch);

        model = new PrinterModel();
        model.setId(5L);
        model.setModelCode("HKA-80");

        orden = new FacturaComercial();
        setId(orden, 100L);
        orden.setCompany(company);
        orden.setMontoTotal(new BigDecimal("4000.00"));
        orden.setMontoMinimo(new BigDecimal("2000.00"));
        orden.setFacturacionAutomatica(true);

        line = new FacturaComercialItem();
        line.setId(200L);
        line.setFacturaComercial(orden);
        line.setModel(model);
        line.setCantidad(4);
        line.setPrecioUnitario(new BigDecimal("1000.00"));

        User supportUser = new User();
        supportUser.setId(77L);
        supportUser.setName("Soporte Test");
        supportUser.setRole(Role.SUPPORT);
        when(securityScope.currentUser()).thenReturn(supportUser);

        when(facturaRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(orden));
        when(distributorRepository.findByBranch_Company_Id(10L)).thenReturn(List.of(distributor));
        when(itemRepository.findAllByIdInWithModel(any())).thenReturn(List.of(line));
        when(guiaRepository.findTopByOrderByIdDesc()).thenReturn(Optional.empty());
        when(guiaRepository.existsByNroGuiaIgnoreCase(any())).thenReturn(false);
        when(guiaRepository.saveAndFlush(any(GuiaDespacho.class))).thenAnswer(inv -> {
            GuiaDespacho g = inv.getArgument(0);
            g.setId(500L);
            return g;
        });
        when(guiaItemRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
        when(facturaEmitidaItemRepository.findByOrdenId(100L)).thenReturn(List.of());

        service = new DispatchGuideService(
                facturaRepository,
                itemRepository,
                guiaRepository,
                guiaItemRepository,
                printerRepository,
                pagoRepository,
                facturacionAutomaticaService,
                facturaEmitidaItemRepository,
                distributorRepository,
                securityScope);
    }

    @Test
    void create_rejectsWhenMinimumPaymentIsNotCovered() {
        when(pagoRepository.sumMontoByFacturaComercialId(100L)).thenReturn(new BigDecimal("1500.00"));

        DispatchGuideItemRequest itemReq = new DispatchGuideItemRequest();
        itemReq.setImpresoraId(1L);
        itemReq.setFacturaComercialItemId(200L);
        DispatchGuideRequest request = new DispatchGuideRequest();
        request.setItems(List.of(itemReq));

        assertThatThrownBy(() -> service.create(100L, request))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void create_convertsWarehousePrintersToConsignmentAutoGeneratesGuideNumberAndTriggersBilling() {
        when(pagoRepository.sumMontoByFacturaComercialId(100L)).thenReturn(new BigDecimal("2000.00"));

        Printer p1 = warehousePrinter(1L, "GRA0000001");
        Printer p2 = warehousePrinter(2L, "GRA0000002");
        when(printerRepository.findAllById(any())).thenReturn(List.of(p1, p2));
        when(facturacionAutomaticaService.evaluar(100L)).thenAnswer(inv -> {
            p1.setStatus(PrinterStatus.ASIGNADA);
            p1.setPaid(Boolean.TRUE);
            return BillingEvaluationResponse.builder()
                    .facturaComercialId(100L)
                    .facturacionAutomatica(true)
                    .emitida(true)
                    .totalUsd(new BigDecimal("1000.00"))
                    .seriales(List.of("GRA0000001"))
                    .build();
        });

        DispatchGuideRequest request = new DispatchGuideRequest();
        request.setItems(List.of(guideItemReq(1L, 200L), guideItemReq(2L, 200L)));

        DispatchGuideResponse response = service.create(100L, request);

        assertThat(response.getNroGuia()).isEqualTo("GD-0001");
        assertThat(response.getCreatedByName()).isEqualTo("Soporte Test");
        assertThat(response.getDistributorId()).isEqualTo(30L);
        assertThat(p1.getFacturaComercial()).isSameAs(orden);
        assertThat(p1.getDistributor()).isSameAs(distributor);
        assertThat(p1.getStatus()).isEqualTo(PrinterStatus.ASIGNADA);
        assertThat(p1.getPaid()).isTrue();
        assertThat(p2.getStatus()).isEqualTo(PrinterStatus.EN_CONSIGNACION);
        assertThat(p2.getPaid()).isFalse();
        assertThat(response.getFacturacion().isEmitida()).isTrue();
    }

    private Printer warehousePrinter(Long id, String serial) {
        Printer p = new Printer();
        p.setId(id);
        p.setFiscalSerial(serial);
        p.setModel(model);
        p.setStatus(PrinterStatus.SIN_ASIGNAR);
        p.setPaid(Boolean.FALSE);
        return p;
    }

    private static DispatchGuideItemRequest guideItemReq(Long printerId, Long lineId) {
        DispatchGuideItemRequest r = new DispatchGuideItemRequest();
        r.setImpresoraId(printerId);
        r.setFacturaComercialItemId(lineId);
        return r;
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
