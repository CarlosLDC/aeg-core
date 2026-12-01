package com.aeg.core.tools.mqtt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.aeg.core.enajenacion.mqtt.dto.FiscalMqttResponseItem;
import com.aeg.core.mqtt.dto.ToolsMqttStatusResponse;
import com.aeg.core.mqtt.dto.ToolsTaxModeReadResponse;
import com.fasterxml.jackson.databind.ObjectMapper;

class ToolsMqttResponseParserTest {

    private ToolsMqttResponseParser parser;

    @BeforeEach
    void setUp() {
        parser = new ToolsMqttResponseParser(new ObjectMapper());
    }

    @Test
    void parseStatusReturnsSeniatOnlineForObjectDataS() {
        String dataS = """
                {"ConexionWifi":"AP_IoT_Home_CANTV","direccionIP":"192.168.1.101",\
                "EstatusSeniat":"EN LINEA","NroUltZEmit":2,"NroUltZTx":0,"DiasSinTx":0}""";
        FiscalMqttResponseItem item = new FiscalMqttResponseItem("StaInf", 0, 1, dataS);

        ToolsMqttStatusResponse response = parser.parseStatus(item);

        assertTrue(response.success());
        assertEquals("EN LINEA", response.seniatStatus());
        assertEquals("AP_IoT_Home_CANTV", response.additionalInfo().wifiNetwork());
        assertEquals("192.168.1.101", response.additionalInfo().ipAddress());
        assertEquals(2, response.additionalInfo().lastZReport());
        assertTrue(ToolsMqttResponseParser.isStatusResponse(item));
    }

    @Test
    void parseStatusNormalizesEnLineaVariants() {
        assertEquals("EN LINEA", ToolsMqttResponseParser.normalizeSeniatStatus("EN  LINEA"));
        assertEquals("EN LINEA", ToolsMqttResponseParser.normalizeSeniatStatus("en linea"));
        assertEquals("SIN CONEXION", ToolsMqttResponseParser.normalizeSeniatStatus("OFFLINE"));
    }

    @Test
    void parseStatusReturnsSeniatOnline() {
        String dataS = """
                {"EstatusSeniat":"EN LINEA","ConexionWifi":"AEG-WiFi","direccionIP":"192.168.1.10",\
                "NroUltZEmit":42,"NroUltZTx":41,"DiasSinTx":0}""";
        FiscalMqttResponseItem item = new FiscalMqttResponseItem("StaInf", 0, null, dataS);

        ToolsMqttStatusResponse response = parser.parseStatus(item);

        assertTrue(response.success());
        assertEquals("EN LINEA", response.seniatStatus());
        assertEquals("AEG-WiFi", response.additionalInfo().wifiNetwork());
        assertEquals("192.168.1.10", response.additionalInfo().ipAddress());
        assertEquals(42, response.additionalInfo().lastZReport());
    }

  @Test
  void parseStatusReturnsSeniatOfflineWithNetworkInfoEvenWhenCodeIsNonZero() {
        String dataS = """
                {"EstatusSeniat":"SIN CONEXION","ConexionWifi":"AP_IoT_HomeP",\
                "direccionIP":"192.168.68.120","NroUltZEmit":2,"NroUltZTx":0,"DiasSinTx":1}""";
        FiscalMqttResponseItem item = new FiscalMqttResponseItem("StaInf", 20, null, dataS);

        ToolsMqttStatusResponse response = parser.parseStatus(item);

        assertTrue(response.success());
        assertEquals("SIN CONEXION", response.seniatStatus());
        assertEquals("AP_IoT_HomeP", response.additionalInfo().wifiNetwork());
        assertEquals("192.168.68.120", response.additionalInfo().ipAddress());
    }

    @Test
    void parseStatusReturnsSinConexionForPrinterMessage() {
        FiscalMqttResponseItem item = new FiscalMqttResponseItem(
                "StaInf", 0, null, "Impresora Apagada");

        ToolsMqttStatusResponse response = parser.parseStatus(item);

        assertTrue(response.success());
        assertEquals("SIN CONEXION", response.seniatStatus());
    }

    @Test
    void isWifiScanResponseDetectsJsonArray() {
        FiscalMqttResponseItem item = new FiscalMqttResponseItem(
                "StaInf", 0, null, "[{\"ssid\":\"Red1\",\"rssi\":-50}]");

        assertTrue(ToolsMqttResponseParser.isWifiScanResponse(item));
        assertFalse(ToolsMqttResponseParser.isStatusResponse(item));
    }

    @Test
    void parseWifiScanUsesQosWhenRssiMissing() {
        FiscalMqttResponseItem item = new FiscalMqttResponseItem(
                "StaInf",
                0,
                null,
                "[{\"ssid\":\"AP_IoT_HomeP\",\"qos\":100},{\"ssid\":\"KENMARY\",\"qos\":32}]");

        var networks = parser.parseWifiScan(item);

        assertEquals(2, networks.size());
        assertEquals("AP_IoT_HomeP", networks.get(0).ssid());
        assertEquals(100, networks.get(0).signal());
        assertEquals("KENMARY", networks.get(1).ssid());
        assertEquals(32, networks.get(1).signal());
    }

    @Test
    void parseWifiConnectAcceptsCodeZeroWithStatusMessage() {
        parser.parseWifiConnect(new FiscalMqttResponseItem(
                "wifiConf", 0, 0, "Configuracion Wi-Fi guardada"));
    }

    @Test
    void parseWifiConnectRejectsNonZeroCode() {
        ToolsMqttOperationException ex = assertThrows(
                ToolsMqttOperationException.class,
                () -> parser.parseWifiConnect(new FiscalMqttResponseItem(
                        "wifiConf", 20, 0, "SSID no puede estar vacio")));
        assertEquals("SSID no puede estar vacio", ex.getMessage());
    }

    @Test
    void parseWifiScanDeduplicatesSsidKeepingBestSignal() {
        FiscalMqttResponseItem item = new FiscalMqttResponseItem(
                "StaInf",
                0,
                null,
                """
                [{"ssid":"AP_IoT_HomeP","qos":44},{"ssid":"AP_IoT_HomeP","qos":100}]\
                """);

        var networks = parser.parseWifiScan(item);

        assertEquals(1, networks.size());
        assertEquals("AP_IoT_HomeP", networks.get(0).ssid());
        assertEquals(100, networks.get(0).signal());
    }

    @Test
    void isHeaderFooterReadResponseDetectsStringArray() {
        String dataS = """
                ["CALLE PRINCIPAL CC ORINOKIA MALL NIVEL PB",\
                "LOCAL PB-C-064A/PB-C-064B SECTOR ALTA VISTA",\
                "PUERTO ORDAZ ZONA POSTAL 8050",\
                "CIUDAD GUAYANA, BOLIVAR",\
                "CONTRIBUYENTE ORDINARIO"]""";
        FiscalMqttResponseItem item = new FiscalMqttResponseItem("StaInf", 0, 0, dataS);

        assertFalse(ToolsMqttResponseParser.isWifiScanResponse(item));
        assertTrue(ToolsMqttResponseParser.isHeaderFooterReadResponse(item));
    }

    @Test
    void parseHeaderFooterJoinsStringArrayLines() {
        String dataS = """
                ["CALLE PRINCIPAL","CIUDAD GUAYANA, BOLIVAR"]""";
        FiscalMqttResponseItem item = new FiscalMqttResponseItem("StaInf", 0, 0, dataS);

        assertEquals(
                "CALLE PRINCIPAL\nCIUDAD GUAYANA, BOLIVAR",
                parser.parseHeaderFooter(item));
    }

    @Test
    void parseHeaderFooterReturnsEmptyForMissingFooterMarker() {
        FiscalMqttResponseItem item = new FiscalMqttResponseItem(
                "StaInf", 0, 0, "SIN PIE DE TICKET FIJOS");

        assertEquals("", parser.parseHeaderFooter(item));
    }

    @Test
    void isClockResponseAndParseClockExtractDateTime() {
        FiscalMqttResponseItem item = new FiscalMqttResponseItem(
                "StaInf", 0, 0, "11/11/2026 14:28:31");

        assertTrue(ToolsMqttResponseParser.isClockResponse(item));
        assertFalse(ToolsMqttResponseParser.isStatusResponse(item));
        assertFalse(ToolsMqttResponseParser.isHeaderFooterReadResponse(item));
        assertEquals("11/11/2026 14:28:31", parser.parseClock(item));
    }

    @Test
    void parseClockRejectsNonZeroCodeAndInvalidPayload() {
        FiscalMqttResponseItem errorItem = new FiscalMqttResponseItem(
                "StaInf", 34, 0, "11/11/2026 14:28:31");
        assertThrows(ToolsMqttOperationException.class, () -> parser.parseClock(errorItem));

        FiscalMqttResponseItem invalidItem = new FiscalMqttResponseItem(
                "StaInf", 0, 0, "NO ES FECHA");
        assertFalse(ToolsMqttResponseParser.isClockResponse(invalidItem));
        assertThrows(ToolsMqttOperationException.class, () -> parser.parseClock(invalidItem));
    }

    @Test
    void detectsAndParsesFiscalizacionModeResponse() {
        FiscalMqttResponseItem ackItem = new FiscalMqttResponseItem("StaInf", 0, 0, "OK");
        assertTrue(ToolsMqttResponseParser.isFiscalizacionModeResponse(ackItem));
        assertEquals("OK", parser.parseFiscalizacionModeResponse(ackItem, true));

        FiscalMqttResponseItem emptyAck = new FiscalMqttResponseItem("StaInf", 0, 0, null);
        assertTrue(ToolsMqttResponseParser.isFiscalizacionModeResponse(emptyAck));
        assertEquals(
                "Fiscalización activada (siFiscaliza).",
                parser.parseFiscalizacionModeResponse(emptyAck, true));
        assertEquals(
                "Fiscalización desactivada (noFiscaliza).",
                parser.parseFiscalizacionModeResponse(emptyAck, false));

        FiscalMqttResponseItem clockItem = new FiscalMqttResponseItem("StaInf", 0, 0, "11/11/2026 14:28:31");
        assertFalse(ToolsMqttResponseParser.isFiscalizacionModeResponse(clockItem));

        FiscalMqttResponseItem errorItem = new FiscalMqttResponseItem("StaInf", 20, 0, "Comando rechazado");
        ToolsMqttOperationException ex = assertThrows(
                ToolsMqttOperationException.class,
                () -> parser.parseFiscalizacionModeResponse(errorItem, false));
        assertEquals("Comando rechazado", ex.getMessage());
    }

    @Test
    void isTaxModeResponseAndParseTaxModeExtractFlagAndRates() {
        FiscalMqttResponseItem included = new FiscalMqttResponseItem(
                "StaInf", 0, 1, "[0,1600,800,3100,0]");

        assertTrue(ToolsMqttResponseParser.isTaxModeResponse(included));
        assertFalse(ToolsMqttResponseParser.isHeaderFooterReadResponse(included));
        assertFalse(ToolsMqttResponseParser.isWifiScanResponse(included));
        assertFalse(ToolsMqttResponseParser.isStatusResponse(included));

        ToolsTaxModeReadResponse response = parser.parseTaxMode(included);
        assertTrue(response.success());
        assertEquals(Boolean.TRUE, response.taxIncluded());
        assertEquals(List.of(0, 1600, 800, 3100, 0), response.rates());

        FiscalMqttResponseItem excluded = new FiscalMqttResponseItem(
                "StaInf", 0, 0, "[0,1600,800,3100,0]");
        ToolsTaxModeReadResponse excludedResponse = parser.parseTaxMode(excluded);
        assertEquals(Boolean.FALSE, excludedResponse.taxIncluded());
    }

    @Test
    void parseTaxModeAndWriteHandleErrorsAndConfirmationMessages() {
        assertThrows(ToolsMqttOperationException.class, () -> parser.parseTaxMode(
                new FiscalMqttResponseItem("StaInf", 20, 0, "[0,1600,800,3100,0]")));
        assertThrows(ToolsMqttOperationException.class, () -> parser.parseTaxMode(
                new FiscalMqttResponseItem("StaInf", 0, 2, "[0,1600,800,3100,0]")));

        parser.parseTaxModeWrite(new FiscalMqttResponseItem("SetImpInc", 0, 1, null));
        parser.parseTaxModeWrite(new FiscalMqttResponseItem(
                "SetImpInc", 0, 1, "Impuesto Incluido Activado"));

        ToolsMqttOperationException ex = assertThrows(
                ToolsMqttOperationException.class,
                () -> parser.parseTaxModeWrite(new FiscalMqttResponseItem(
                        "SetImpInc", 21, 0, "Valor SetImpInc debe ser 0 o 1")));
        assertEquals("Valor SetImpInc debe ser 0 o 1", ex.getMessage());
    }
}
