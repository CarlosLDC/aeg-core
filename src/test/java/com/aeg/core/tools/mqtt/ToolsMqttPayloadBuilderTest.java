package com.aeg.core.tools.mqtt;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

class ToolsMqttPayloadBuilderTest {

    private final ToolsMqttPayloadBuilder builder =
            new ToolsMqttPayloadBuilder(new ObjectMapper());

    @Test
    void buildsReprintPayloadWithTipoReAndNroRegArray() throws Exception {
        String payload = builder.reprintPayload("rFactura", 177);
        JsonNode node = new ObjectMapper().readTree(payload);

        assertThat(node.path("cmd").asText()).isEqualTo("reimRep");
        assertThat(node.path("data").path("tipoRe").asText()).isEqualTo("rFactura");
        assertThat(node.path("data").path("nroReg").get(0).asInt()).isEqualTo(177);
        assertThat(node.path("data").path("impFis").asInt()).isZero();
    }

    @Test
    void buildsReprintPayloadWithImpFisForPhysicalPrint() throws Exception {
        String payload = builder.reprintPayload("rFactura", 177, true);
        JsonNode node = new ObjectMapper().readTree(payload);

        assertThat(node.path("data").path("impFis").asInt()).isEqualTo(1);
    }

    @Test
    void buildsReportXPayloadWithImpFisFlag() throws Exception {
        JsonNode visualize = new ObjectMapper().readTree(builder.reportXPayload(false));
        assertThat(visualize.path("cmd").asText()).isEqualTo("impRepX");
        assertThat(visualize.path("data").path("impFis").asInt()).isZero();

        JsonNode print = new ObjectMapper().readTree(builder.reportXPayload(true));
        assertThat(print.path("cmd").asText()).isEqualTo("impRepX");
        assertThat(print.path("data").path("impFis").asInt()).isEqualTo(1);
    }

    @Test
    void buildsFooterWritePayloadAsLineArray() throws Exception {
        String payload = builder.footerWritePayload("LINEA 1\nLINEA 2\n");
        JsonNode node = new ObjectMapper().readTree(payload);

        assertThat(node.path("cmd").asText()).isEqualTo("pieTiF");
        assertThat(node.path("data").isArray()).isTrue();
        assertThat(node.path("data").get(0).asText()).isEqualTo("LINEA 1");
        assertThat(node.path("data").get(1).asText()).isEqualTo("LINEA 2");
    }

    @Test
    void buildsHeaderWritePayloadWithEncFacFijoArray() throws Exception {
        String payload = builder.headerWritePayload("ENC 1\nENC 2");
        JsonNode node = new ObjectMapper().readTree(payload);

        assertThat(node.path("cmd").asText()).isEqualTo("wFileSPIFF");
        assertThat(node.path("data").path("Access").asText()).isEqualTo("AeG-1968-2024");
        assertThat(node.path("data").path("nameFile").asText()).isEqualTo("paramFacSPIFF.json");
        assertThat(node.path("data").path("contenido").path("encFacFijo").get(0).asText())
                .isEqualTo("ENC 1");
        assertThat(node.path("data").path("contenido").path("encFacFijo").get(1).asText())
                .isEqualTo("ENC 2");
    }

    @Test
    void buildsClockReadPayloadWithStaInfVerFecHor() throws Exception {
        String payload = builder.clockReadPayload();
        JsonNode node = new ObjectMapper().readTree(payload);

        assertThat(node.path("cmd").asText()).isEqualTo("StaInf");
        assertThat(node.path("data").path("status").asText()).isEqualTo("verFecHor");
    }

    @Test
    void buildsFiscalizacionModePayloadsForSiAndNoFiscaliza() throws Exception {
        JsonNode onNode = new ObjectMapper().readTree(builder.fiscalizacionModePayload(true));
        assertThat(onNode.path("cmd").asText()).isEqualTo("StaInf");
        assertThat(onNode.path("data").path("status").asText()).isEqualTo("siFiscaliza");

        JsonNode offNode = new ObjectMapper().readTree(builder.fiscalizacionModePayload(false));
        assertThat(offNode.path("cmd").asText()).isEqualTo("StaInf");
        assertThat(offNode.path("data").path("status").asText()).isEqualTo("noFiscaliza");
    }

    @Test
    void buildsTaxModeReadAndWritePayloads() throws Exception {
        JsonNode read = new ObjectMapper().readTree(builder.taxModeReadPayload());
        assertThat(read.path("cmd").asText()).isEqualTo("StaInf");
        assertThat(read.path("data").path("status").asText()).isEqualTo("tasaImpIncluido");

        JsonNode enable = new ObjectMapper().readTree(builder.taxModeWritePayload(true));
        assertThat(enable.path("cmd").asText()).isEqualTo("SetImpInc");
        assertThat(enable.path("data").asInt()).isEqualTo(1);

        JsonNode disable = new ObjectMapper().readTree(builder.taxModeWritePayload(false));
        assertThat(disable.path("cmd").asText()).isEqualTo("SetImpInc");
        assertThat(disable.path("data").asInt()).isZero();
    }
}
