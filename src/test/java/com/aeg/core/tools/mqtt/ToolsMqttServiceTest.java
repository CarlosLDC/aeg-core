package com.aeg.core.tools.mqtt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import com.aeg.core.enajenacion.mqtt.EnajenacionProtocolException;
import com.aeg.core.enajenacion.mqtt.FiscalMqttSyncResponseAwaiter;
import com.aeg.core.enajenacion.mqtt.FiscalMqttSyncResponseAwaiter.ToolsMqttTextChunksResult;
import com.aeg.core.enajenacion.mqtt.dto.FiscalMqttResponseItem;
import com.aeg.core.mqtt.MqttService;
import com.aeg.core.mqtt.dto.ToolsFormasPagoReadResponse;
import com.aeg.core.mqtt.dto.ToolsMqttClockResponse;
import com.aeg.core.mqtt.dto.ToolsMqttSimpleResponse;
import com.aeg.core.mqtt.dto.ToolsMqttStatusResponse;
import com.aeg.core.mqtt.dto.ToolsReportZResponse;
import com.aeg.core.mqtt.dto.ToolsReprintResponse;
import com.aeg.core.mqtt.dto.ToolsTaxModeReadResponse;
import com.aeg.core.mqtt.dto.ToolsWifiScanResponse;
import com.aeg.core.distributor.Distributor;
import com.aeg.core.printer.Printer;
import com.aeg.core.printer.PrinterRepository;
import com.aeg.core.security.Role;
import com.aeg.core.security.SecurityScopeService;
import com.aeg.core.security.User;
import com.aeg.core.tools.mqtt.BrokerMigrationLegacyClient.LegacyBrokerTimeoutException;
import com.aeg.core.tools.mqtt.BrokerMigrationLegacyClient.LegacyTextChunksState;
import com.fasterxml.jackson.databind.ObjectMapper;

class ToolsMqttServiceTest {

    private static final String MAC = "F412FACECEB8";
    private static final String STATUS_DATA_S = """
            {"EstatusSeniat":"EN LINEA","ConexionWifi":"AP_Oficina","direccionIP":"192.168.1.50","NroUltZEmit":12,"NroUltZTx":11,"DiasSinTx":0}""";

    private final ObjectMapper objectMapper = new ObjectMapper();
    private PrinterRepository repo;
    private SecurityScopeService securityScope;
    private BrokerMigrationLegacyClient legacyClient;
    private FiscalMqttSyncResponseAwaiter awaiter;
    private MqttService mqttService;
    private ToolsMqttSettings settings;
    private ToolsMqttPayloadBuilder payloadBuilder;
    private ToolsMqttService service;
    private ToolsTestDocumentsService testDocumentsService;

    @BeforeEach
    void setUp() {
        repo = mock(PrinterRepository.class);
        Printer printer = new Printer();
        printer.setMacAddress("F4:12:FA:CE:CE:B8");
        printer.setFiscalSerial("GRA0000017");
        when(repo.findById(1L)).thenReturn(Optional.of(printer));

        securityScope = mock(SecurityScopeService.class);
        legacyClient = mock(BrokerMigrationLegacyClient.class);
        awaiter = mock(FiscalMqttSyncResponseAwaiter.class);
        mqttService = mock(MqttService.class);
        payloadBuilder = new ToolsMqttPayloadBuilder(objectMapper);
        ToolsMqttResponseParser responseParser = new ToolsMqttResponseParser(objectMapper);
        settings = mock(ToolsMqttSettings.class);
        when(settings.statusTimeoutSeconds()).thenReturn(2);
        when(settings.wifiScanTimeoutSeconds()).thenReturn(2);
        when(settings.wifiTimeoutSeconds()).thenReturn(2);
        when(settings.reportZTimeoutSeconds()).thenReturn(2);
        when(settings.formasPagoTimeoutSeconds()).thenReturn(2);
        when(settings.reprintTimeoutSeconds()).thenReturn(2);
        when(settings.defaultTimeoutSeconds()).thenReturn(2);
        when(settings.testInvoiceTimeoutSeconds()).thenReturn(2);
        when(settings.testNoteTimeoutSeconds()).thenReturn(2);
        when(settings.testGenerateZTimeoutSeconds()).thenReturn(2);

        service = new ToolsMqttService(
                repo,
                securityScope,
                mqttService,
                awaiter,
                payloadBuilder,
                responseParser,
                settings,
                legacyClient);

        testDocumentsService = new ToolsTestDocumentsService(
                repo,
                securityScope,
                mqttService,
                awaiter,
                new ToolsTestDocumentsPayloadBuilder(objectMapper),
                settings,
                legacyClient);
    }

    @Test
    @SuppressWarnings("unchecked")
    void requestStatusReturnsNewBrokerWhenAnsweredOnMainBroker() {
        FiscalMqttResponseItem item = new FiscalMqttResponseItem("StaInf", 0, 0, STATUS_DATA_S);
        when(awaiter.registerWithMatcher(eq(MAC), any())).thenReturn(CompletableFuture.completedFuture(item));
        when(legacyClient.publishAndAwaitItem(eq(MAC), anyString(), any(Predicate.class), anyInt()))
                .thenThrow(new LegacyBrokerTimeoutException("timeout"));

        ToolsMqttStatusResponse status = service.requestStatus(1L);

        assertTrue(status.success());
        assertEquals("EN LINEA", status.seniatStatus());
        assertEquals("AP_Oficina", status.additionalInfo().wifiNetwork());
        assertEquals("192.168.1.50", status.additionalInfo().ipAddress());
        assertFalse(Boolean.TRUE.equals(status.legacyBroker()));
    }

    @Test
    @SuppressWarnings("unchecked")
    void requestStatusDetectsWifiStatusFromLegacyBroker() {
        FiscalMqttResponseItem item = new FiscalMqttResponseItem("StaInf", 0, 0, STATUS_DATA_S);
        when(awaiter.registerWithMatcher(eq(MAC), any())).thenReturn(new CompletableFuture<>());
        when(legacyClient.publishAndAwaitItem(eq(MAC), anyString(), any(Predicate.class), anyInt())).thenReturn(item);

        ToolsMqttStatusResponse status = service.requestStatus(1L);

        assertTrue(status.success());
        assertEquals("EN LINEA", status.seniatStatus());
        assertEquals("AP_Oficina", status.additionalInfo().wifiNetwork());
        assertEquals("192.168.1.50", status.additionalInfo().ipAddress());
        assertTrue(Boolean.TRUE.equals(status.legacyBroker()));
    }

    @Test
    @SuppressWarnings("unchecked")
    void requestStatusThrowsTimeoutWhenNeitherBrokerAnswers() {
        CompletableFuture<FiscalMqttResponseItem> failedMain = new CompletableFuture<>();
        failedMain.completeExceptionally(new LegacyBrokerTimeoutException("timeout"));
        when(awaiter.registerWithMatcher(eq(MAC), any())).thenReturn(failedMain);
        when(legacyClient.publishAndAwaitItem(eq(MAC), anyString(), any(Predicate.class), anyInt()))
                .thenThrow(new LegacyBrokerTimeoutException("timeout"));

        EnajenacionProtocolException ex = assertThrows(
                EnajenacionProtocolException.class, () -> service.requestStatus(1L));
        assertTrue(ex.getMessage().contains("La impresora no respondió a tiempo"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void wifiAndFormasPagoAndReportZFallbackToLegacyBroker() {
        when(awaiter.registerWithMatcher(eq(MAC), any())).thenReturn(new CompletableFuture<>());
        when(awaiter.register(eq(MAC), anyString())).thenReturn(new CompletableFuture<>());

        FiscalMqttResponseItem wifiItem = new FiscalMqttResponseItem(
                "StaInf", 0, 0, "[{\"ssid\":\"RedFiscal\",\"rssi\":-50}]");
        when(legacyClient.publishAndAwaitItem(eq(MAC), anyString(), any(Predicate.class), anyInt()))
                .thenReturn(wifiItem);

        ToolsWifiScanResponse scanResponse = service.scanWifi(1L);
        assertTrue(scanResponse.success());
        assertEquals(1, scanResponse.networks().size());
        assertEquals("RedFiscal", scanResponse.networks().get(0).ssid());

        FiscalMqttResponseItem fpItem = new FiscalMqttResponseItem(
                "StaInf", 0, 0, "{\"[1]EFECTIVO\":\"ACTIVO\",\"[2]PUNTO DE VENTA\":\"ACTIVO\"}");
        when(legacyClient.publishAndAwaitItem(eq(MAC), anyString(), any(Predicate.class), anyInt()))
                .thenReturn(fpItem);

        ToolsFormasPagoReadResponse fpResponse = service.readFormasPago(1L);
        assertTrue(fpResponse.success());
        assertEquals(2, fpResponse.formasPago().size());

        FiscalMqttResponseItem repZItem = new FiscalMqttResponseItem(
                "getRepZ", 0, 0, "{\"NroZ\":15,\"FechaZ\":\"23/10/2026\"}");
        when(legacyClient.publishAndAwaitItem(eq(MAC), anyString(), eq(ToolsMqttConstants.CMD_GET_REP_Z), anyInt()))
                .thenReturn(repZItem);

        ToolsReportZResponse zResponse = service.listReportZ(1L);
        assertTrue(zResponse.success());
        assertEquals(15, zResponse.report().report().get("NroZ"));
    }

    @Test
    void reprintAndRebootAndTestDocumentsWorkOnLegacyBrokerContingency() {
        when(awaiter.registerTextChunks(eq(MAC), eq(ToolsMqttConstants.CMD_REIM_REP)))
                .thenReturn(new CompletableFuture<>());
        ToolsMqttTextChunksResult chunks = new ToolsMqttTextChunksResult(
                List.of("SENIAT\n", "FACTURA #1\n"),
                new FiscalMqttResponseItem(ToolsMqttConstants.CMD_REIM_REP, 0, 0, null));
        when(legacyClient.publishAndAwaitTextChunks(eq(MAC), anyString(), eq(ToolsMqttConstants.CMD_REIM_REP), anyInt()))
                .thenReturn(chunks);

        ToolsReprintResponse reprintResponse = service.reprint(1L, "FAC", 1, "visualize");
        assertTrue(reprintResponse.success());
        assertTrue(reprintResponse.escPosContent().contains("FACTURA #1"));

        doThrow(new RuntimeException("main broker down"))
                .when(mqttService).publish(anyString(), anyString());

        ToolsMqttSimpleResponse rebootResponse = service.rebootPrinter(1L);
        assertTrue(rebootResponse.success());
        verify(legacyClient).publishFireAndForget(eq(MAC), anyString());

        when(awaiter.register(eq(MAC), eq(ToolsMqttConstants.CMD_END_FAC)))
                .thenReturn(new CompletableFuture<>());
        when(legacyClient.publishSequenceAndAwaitItem(
                eq(MAC), anyList(), anyInt(), eq(ToolsMqttConstants.CMD_END_FAC), anyInt()))
                .thenReturn(new FiscalMqttResponseItem(ToolsMqttConstants.CMD_END_FAC, 0, 0, null));

        ToolsMqttSimpleResponse testInvoice = testDocumentsService.sendTestInvoice(1L);
        assertTrue(testInvoice.success());
    }

    @Test
    void legacyClientExtractsMatchingResponseItemFromObjectAndArray() {
        BrokerMigrationLegacyClient realLegacyClient = new BrokerMigrationLegacyClient(objectMapper);
        String rawObject = """
                {"cmd":"StaInf","code":0,"dataD":0,"dataS":{"EstatusSeniat":"EN LINEA","ConexionWifi":"MiRed","direccionIP":"10.0.0.15"}}""";
        FiscalMqttResponseItem extracted = realLegacyClient.extractMatchingResponseItem(
                rawObject, ToolsMqttResponseParser::isStatusResponse);
        assertNotNull(extracted);
        assertTrue(extracted.dataS().contains("MiRed"));

        String rawArray = "[" + rawObject + "]";
        FiscalMqttResponseItem extractedFromArray = realLegacyClient.extractMatchingResponseItem(
                rawArray, ToolsMqttResponseParser::isStatusResponse);
        assertNotNull(extractedFromArray);
        assertTrue(extractedFromArray.dataS().contains("10.0.0.15"));
    }

    @Test
    void legacyClientProcessesTextChunksFromDocumentoAndRespuestaTopics() {
        BrokerMigrationLegacyClient realLegacyClient = new BrokerMigrationLegacyClient(objectMapper);
        String docTopic = "/" + MAC + "/AEG_Fiscal/Integracion/Documento";
        String respTopic = "/" + MAC + "/AEG_Fiscal/Integracion/Respuesta";

        LegacyTextChunksState docState = new LegacyTextChunksState("reimRep");
        assertNull(realLegacyClient.processTextChunksMessage(docState, docTopic, "LINEA 1"));
        assertNull(realLegacyClient.processTextChunksMessage(docState, docTopic, "LINEA 2"));
        ToolsMqttTextChunksResult docResult = realLegacyClient.processTextChunksMessage(docState, docTopic, "-1");
        assertNotNull(docResult);
        assertEquals(2, docResult.chunks().size());
        assertEquals(0, docResult.terminal().code());

        LegacyTextChunksState respState = new LegacyTextChunksState("impRepX");
        assertNull(realLegacyClient.processTextChunksMessage(respState, respTopic, "REPORTE X\n"));
        ToolsMqttTextChunksResult respResult = realLegacyClient.processTextChunksMessage(
                respState, respTopic, "{\"cmd\":\"impRepX\",\"code\":0}");
        assertNotNull(respResult);
        assertEquals(1, respResult.chunks().size());
        assertEquals(0, respResult.terminal().code());
    }

    @Test
    @SuppressWarnings("unchecked")
    void readClockWorksOnMainAndLegacyBrokers() {
        FiscalMqttResponseItem clockItem = new FiscalMqttResponseItem(
                "StaInf", 0, 0, "11/11/2026 14:30:00");
        when(awaiter.registerWithMatcher(eq(MAC), any())).thenReturn(CompletableFuture.completedFuture(clockItem));
        when(legacyClient.publishAndAwaitItem(eq(MAC), anyString(), any(Predicate.class), anyInt()))
                .thenThrow(new LegacyBrokerTimeoutException("timeout"));

        ToolsMqttClockResponse mainResponse = service.readClock(1L);
        assertTrue(mainResponse.success());
        assertEquals("11/11/2026 14:30:00", mainResponse.dateTime());

        when(awaiter.registerWithMatcher(eq(MAC), any())).thenReturn(new CompletableFuture<>());
        when(legacyClient.publishAndAwaitItem(eq(MAC), anyString(), any(Predicate.class), anyInt()))
                .thenReturn(clockItem);

        ToolsMqttClockResponse legacyResponse = service.readClock(1L);
        assertTrue(legacyResponse.success());
        assertEquals("11/11/2026 14:30:00", legacyResponse.dateTime());
    }

    @Test
    @SuppressWarnings("unchecked")
    void setFiscalizacionModeOnlyAllowsPrinter277AndPublishesStaInf() {
        assertThrows(AccessDeniedException.class, () -> service.setFiscalizacionMode(1L, true));
        verify(mqttService, never()).publish(anyString(), anyString());

        assertFalse(ToolsMqttService.isSpecialPrinter277("GRA0001277"));
        assertFalse(ToolsMqttService.isSpecialPrinter277("GRA0000278"));
        assertFalse(ToolsMqttService.isSpecialPrinter277("GRA0001148"));
        assertFalse(ToolsMqttService.isSpecialPrinter277("GRA0001480"));
        assertFalse(ToolsMqttService.isSpecialPrinter277(null));
        assertTrue(ToolsMqttService.isSpecialPrinter277("GRA0000277"));
        assertTrue(ToolsMqttService.isSpecialPrinter277("GRA0000148"));
        assertTrue(ToolsMqttService.isSpecialPrinter277("148"));

        Printer printer277 = new Printer();
        printer277.setMacAddress("F4:12:FA:CE:CE:B8");
        printer277.setFiscalSerial("GRA0000277");
        Distributor distributor = new Distributor();
        distributor.setId(42L);
        printer277.setDistributor(distributor);
        when(repo.findById(277L)).thenReturn(Optional.of(printer277));
        when(securityScope.isAdmin()).thenReturn(true);

        FiscalMqttResponseItem okItem = new FiscalMqttResponseItem("StaInf", 0, 0, null);
        when(awaiter.registerWithMatcher(eq(MAC), any())).thenReturn(CompletableFuture.completedFuture(okItem));
        when(legacyClient.publishAndAwaitItem(eq(MAC), anyString(), any(Predicate.class), anyInt()))
                .thenThrow(new LegacyBrokerTimeoutException("timeout"));

        ToolsMqttSimpleResponse onResult = service.setFiscalizacionMode(277L, true);
        assertTrue(onResult.success());
        verify(mqttService).publish(
                eq("/" + MAC + "/AEG_Fiscal/Integracion/Comando"),
                eq(payloadBuilder.fiscalizacionModePayload(true)));

        when(awaiter.registerWithMatcher(eq(MAC), any())).thenReturn(CompletableFuture.completedFuture(okItem));
        ToolsMqttSimpleResponse offResult = service.setFiscalizacionMode(277L, false);
        assertTrue(offResult.success());
        verify(mqttService).publish(
                eq("/" + MAC + "/AEG_Fiscal/Integracion/Comando"),
                eq(payloadBuilder.fiscalizacionModePayload(false)));
    }

    @Test
    @SuppressWarnings("unchecked")
    void setFiscalizacionModeAllowsOwningDistributorAndRejectsOtherRoles() {
        Printer printer277 = new Printer();
        printer277.setMacAddress("F4:12:FA:CE:CE:B8");
        printer277.setFiscalSerial("GRA0000277");
        Distributor distributor = new Distributor();
        distributor.setId(42L);
        printer277.setDistributor(distributor);
        when(repo.findById(277L)).thenReturn(Optional.of(printer277));
        when(securityScope.isAdmin()).thenReturn(false);

        User technician = User.builder().role(Role.TECHNICIAN).branchId(10L).build();
        when(securityScope.currentUser()).thenReturn(technician);
        assertThrows(AccessDeniedException.class, () -> service.setFiscalizacionMode(277L, true));
        verify(mqttService, never()).publish(anyString(), anyString());

        User otherDistributor = User.builder().role(Role.DISTRIBUTOR).distributorId(99L).build();
        when(securityScope.currentUser()).thenReturn(otherDistributor);
        assertThrows(AccessDeniedException.class, () -> service.setFiscalizacionMode(277L, true));
        verify(mqttService, never()).publish(anyString(), anyString());

        User owningDistributor = User.builder().role(Role.DISTRIBUTOR).distributorId(42L).build();
        when(securityScope.currentUser()).thenReturn(owningDistributor);
        FiscalMqttResponseItem okItem = new FiscalMqttResponseItem("StaInf", 0, 0, null);
        when(awaiter.registerWithMatcher(eq(MAC), any())).thenReturn(CompletableFuture.completedFuture(okItem));
        when(legacyClient.publishAndAwaitItem(eq(MAC), anyString(), any(Predicate.class), anyInt()))
                .thenThrow(new LegacyBrokerTimeoutException("timeout"));

        ToolsMqttSimpleResponse result = service.setFiscalizacionMode(277L, true);
        assertTrue(result.success());
        verify(mqttService).publish(
                eq("/" + MAC + "/AEG_Fiscal/Integracion/Comando"),
                eq(payloadBuilder.fiscalizacionModePayload(true)));

        Printer printer148 = new Printer();
        printer148.setMacAddress("F4:12:FA:CE:CE:B8");
        printer148.setFiscalSerial("GRA0000148");
        printer148.setDistributor(distributor);
        when(repo.findById(148L)).thenReturn(Optional.of(printer148));
        when(awaiter.registerWithMatcher(eq(MAC), any())).thenReturn(CompletableFuture.completedFuture(okItem));

        ToolsMqttSimpleResponse result148 = service.setFiscalizacionMode(148L, false);
        assertTrue(result148.success());
        verify(mqttService).publish(
                eq("/" + MAC + "/AEG_Fiscal/Integracion/Comando"),
                eq(payloadBuilder.fiscalizacionModePayload(false)));
    }

    @Test
    @SuppressWarnings("unchecked")
    void readAndWriteTaxModeWorkOnMainAndLegacyBrokers() {
        FiscalMqttResponseItem readItem = new FiscalMqttResponseItem(
                "StaInf", 0, 1, "[0,1600,800,3100,0]");
        when(awaiter.registerWithMatcher(eq(MAC), any())).thenReturn(CompletableFuture.completedFuture(readItem));
        when(legacyClient.publishAndAwaitItem(eq(MAC), anyString(), any(Predicate.class), anyInt()))
                .thenThrow(new LegacyBrokerTimeoutException("timeout"));

        ToolsTaxModeReadResponse readResponse = service.readTaxMode(1L);
        assertTrue(readResponse.success());
        assertEquals(Boolean.TRUE, readResponse.taxIncluded());
        assertEquals(List.of(0, 1600, 800, 3100, 0), readResponse.rates());

        FiscalMqttResponseItem writeOk = new FiscalMqttResponseItem(
                "SetImpInc", 0, 0, "Impuesto Excluido Activado");
        when(awaiter.register(eq(MAC), eq("SetImpInc"))).thenReturn(CompletableFuture.completedFuture(writeOk));
        when(legacyClient.publishAndAwaitItem(eq(MAC), anyString(), eq("SetImpInc"), anyInt()))
                .thenThrow(new LegacyBrokerTimeoutException("timeout"));

        ToolsMqttSimpleResponse writeResponse = service.writeTaxMode(1L, false);
        assertTrue(writeResponse.success());

        FiscalMqttResponseItem writeError = new FiscalMqttResponseItem(
                "SetImpInc", 21, 0, "Valor SetImpInc debe ser 0 o 1");
        when(awaiter.register(eq(MAC), eq("SetImpInc"))).thenReturn(CompletableFuture.completedFuture(writeError));

        ToolsMqttSimpleResponse failedResponse = service.writeTaxMode(1L, true);
        assertFalse(failedResponse.success());
        assertEquals("Valor SetImpInc debe ser 0 o 1", failedResponse.message());
    }

    @Test
    @SuppressWarnings("unchecked")
    void mainBrokerFastReplyDoesNotTouchLegacyBroker() {
        FiscalMqttResponseItem item = new FiscalMqttResponseItem("StaInf", 0, 0, STATUS_DATA_S);
        when(awaiter.registerWithMatcher(eq(MAC), any())).thenReturn(CompletableFuture.completedFuture(item));

        ToolsMqttStatusResponse status = service.requestStatus(1L);

        assertTrue(status.success());
        assertFalse(Boolean.TRUE.equals(status.legacyBroker()));
        verify(legacyClient, never()).publishAndAwaitItem(anyString(), anyString(), any(Predicate.class), anyInt());
    }

    @Test
    @SuppressWarnings("unchecked")
    void mainBrokerPublishFailureImmediatelyFallsBackToLegacyBroker() {
        FiscalMqttResponseItem item = new FiscalMqttResponseItem("StaInf", 0, 0, STATUS_DATA_S);
        when(awaiter.registerWithMatcher(eq(MAC), any())).thenReturn(new CompletableFuture<>());
        doThrow(new RuntimeException("main broker down"))
                .when(mqttService).publish(anyString(), anyString());
        when(legacyClient.publishAndAwaitItem(eq(MAC), anyString(), any(Predicate.class), anyInt()))
                .thenReturn(item);

        ToolsMqttStatusResponse status = service.requestStatus(1L);

        assertTrue(status.success());
        assertTrue(Boolean.TRUE.equals(status.legacyBroker()));
        verify(legacyClient).publishAndAwaitItem(eq(MAC), anyString(), any(Predicate.class), anyInt());
    }
}
