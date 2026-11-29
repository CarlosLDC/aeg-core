package com.aeg.core.mqtt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.aeg.core.enajenacion.mqtt.EnajenacionContext;
import com.aeg.core.enajenacion.mqtt.EnajenacionMqttOrchestrator;
import com.aeg.core.enajenacion.mqtt.EnajenacionPreconditionValidator;
import com.aeg.core.enajenacion.mqtt.EnajenacionTestInvoiceService;
import com.aeg.core.enajenacion.mqtt.EnajenacionSession;
import com.aeg.core.enajenacion.mqtt.EnajenacionSessionRegistry;
import com.aeg.core.enajenacion.mqtt.EnajenacionSessionState;
import com.aeg.core.enajenacion.mqtt.activity.EnajenacionActivityDirection;
import com.aeg.core.enajenacion.mqtt.activity.EnajenacionActivityEntry;
import com.aeg.core.enajenacion.mqtt.activity.EnajenacionActivityResult;
import com.aeg.core.enajenacion.mqtt.activity.EnajenacionActivityStore;
import com.aeg.core.enajenacion.mqtt.activity.InMemoryEnajenacionActivityPersistence;
import com.aeg.core.mqtt.dto.EnajenacionActiveSessionResponse;
import com.aeg.core.mqtt.dto.EnajenacionRetryRequest;

@ExtendWith(MockitoExtension.class)
class EnajenacionMqttAdminControllerTest {

    private static final String MAC = "206EF1884C68";

    @Mock
    private EnajenacionPreconditionValidator preconditionValidator;

    @Mock
    private EnajenacionTestInvoiceService testInvoiceService;

    @Mock
    private EnajenacionMqttOrchestrator orchestrator;

    private EnajenacionActivityStore activityStore;
    private EnajenacionSessionRegistry sessionRegistry;
    private EnajenacionMqttAdminController controller;

    @BeforeEach
    void setUp() {
        activityStore = new EnajenacionActivityStore(new InMemoryEnajenacionActivityPersistence());
        sessionRegistry = new EnajenacionSessionRegistry();
        controller = new EnajenacionMqttAdminController(
                preconditionValidator, activityStore, sessionRegistry, testInvoiceService, orchestrator);
    }

  @Test
  void clearActivityRemovesEntries() {
    activityStore.record(EnajenacionActivityEntry.create(
        MAC,
        1L,
        "GRA0000017",
        EnajenacionActivityDirection.INBOUND,
        "/" + MAC + "/AEG_Fiscal/Integracion/CmdServer",
        "{\"cmd\":\"ptrEnajenar\"}",
        EnajenacionActivityResult.RECEIVED,
        null,
        null));

    controller.clearActivity();

    var response = controller.activity(10, 0, null, null, null, null, false);
    assertThat(response.total()).isEqualTo(0);
    assertThat(response.entries()).isEmpty();
  }

  @Test
  void activityReturnsRecentEntries() {
        activityStore.record(EnajenacionActivityEntry.create(
                MAC,
                1L,
                "GRA0000017",
                EnajenacionActivityDirection.INBOUND,
                "/" + MAC + "/AEG_Fiscal/Integracion/CmdServer",
                "{\"cmd\":\"ptrEnajenar\"}",
                EnajenacionActivityResult.RECEIVED,
                null,
                null));

        var response = controller.activity(10, 0, null, null, null, null, false);

        assertThat(response.total()).isEqualTo(1);
        assertThat(response.entries().get(0).mac()).isEqualTo(MAC);
        assertThat(response.entries().get(0).result()).isEqualTo(EnajenacionActivityResult.RECEIVED);
    }

    @Test
    void sessionsReturnsActiveSessions() {
        EnajenacionContext context = new EnajenacionContext(
                "GRA0000017",
                "20:6E:F1:88:4C:68",
                1L,
                "J-12345678-9",
                "ACME",
                "CONTRIBUYENTE ORDINARIO",
                "Address",
                "Line 2",
                "Caracas, DC",
                java.util.List.of("Address", "Line 2", "Caracas, DC", "CONTRIBUYENTE ORDINARIO"),
                java.util.List.of());
        EnajenacionSession session = new EnajenacionSession(MAC, 1L, context);
        session.setState(EnajenacionSessionState.DNF_SENT);
        sessionRegistry.register(session);

        List<EnajenacionActiveSessionResponse> sessions = controller.sessions();

        assertThat(sessions).hasSize(1);
        assertThat(sessions.get(0).mac()).isEqualTo(MAC);
        assertThat(sessions.get(0).ptrReg()).isEqualTo("GRA0000017");
        assertThat(sessions.get(0).state()).isEqualTo(EnajenacionSessionState.DNF_SENT);
    }

    @Test
    void retryStartsManualEnajenacionSessionAndReturnsAccepted() {
        EnajenacionContext context = new EnajenacionContext(
                "GRA0000017",
                "20:6E:F1:88:4C:68",
                1L,
                "J-12345678-9",
                "ACME",
                "CONTRIBUYENTE ORDINARIO",
                "Address",
                "Line 2",
                "Caracas, DC",
                java.util.List.of("Address", "Line 2", "Caracas, DC", "CONTRIBUYENTE ORDINARIO"),
                java.util.List.of());
        EnajenacionSession session = new EnajenacionSession(MAC, 1L, context);
        session.setState(EnajenacionSessionState.DNF_SENT);
        when(orchestrator.startManualRetry(1L)).thenReturn(session);

        var response = controller.retry(new EnajenacionRetryRequest(1L));

        verify(orchestrator).startManualRetry(1L);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().printerId()).isEqualTo(1L);
        assertThat(response.getBody().ptrReg()).isEqualTo("GRA0000017");
        assertThat(response.getBody().state()).isEqualTo(EnajenacionSessionState.DNF_SENT);
    }
}
