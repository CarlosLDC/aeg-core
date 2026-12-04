package com.aeg.core.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import com.aeg.core.fiscalbook.AegManufacturerProfile;
import com.aeg.core.report.ReportRows.EnajenacionRow;
import com.aeg.core.report.ReportRows.MonthlyDeclaration;

class SeniatReportLogicTest {

    @Test
    void foldsKnownStatesAndAliases() {
        assertThat(VenezuelaStateRegions.match("Miranda").stateLabel()).isEqualTo("MIRANDA");
        assertThat(VenezuelaStateRegions.match("Falcón").stateLabel()).isEqualTo("FALCON");
        assertThat(VenezuelaStateRegions.match("Estado Mérida").stateLabel()).isEqualTo("MÉRIDA");
        assertThat(VenezuelaStateRegions.match("Vargas").stateLabel()).isEqualTo("LA GUAIRA");
        assertThat(VenezuelaStateRegions.match("Distrito Capital").key()).isEqualTo("DISTRITO CAPITAL");
        assertThat(VenezuelaStateRegions.match("Delta Amacuro").stateLabel()).isEqualTo("DELTA AMACURO");
        assertThat(VenezuelaStateRegions.match("Texas")).isNull();
        assertThat(VenezuelaStateRegions.unmatchedLabel("texas")).isEqualTo("TEXAS");
        assertThat(VenezuelaStateRegions.unmatchedLabel("  ")).isEqualTo("SIN ESTADO");
        assertThat(VenezuelaStateRegions.displayState("bolívar")).isEqualTo("BOLIVAR");
    }

    @Test
    void operationDateUsesInstallationInCaracasAndFallsBack() {
        OffsetDateTime lateUtc = OffsetDateTime.parse("2026-01-30T02:30:00Z");
        assertThat(ReportWindows.operationDate(lateUtc, null)).isEqualTo(LocalDate.of(2026, 1, 29));

        OffsetDateTime authorized = OffsetDateTime.parse("2026-02-04T16:00:00Z");
        assertThat(ReportWindows.operationDate(null, authorized)).isEqualTo(LocalDate.of(2026, 2, 4));
        assertThat(ReportWindows.operationDate(null, null)).isNull();

        LocalDate day = LocalDate.of(2026, 1, 29);
        assertThat(ReportWindows.inInclusiveRange(day, day, day)).isTrue();
        assertThat(ReportWindows.inInclusiveRange(day, day.plusDays(1), day.plusDays(2))).isFalse();
        assertThat(ReportWindows.inInclusiveRange(null, day, day)).isFalse();
        assertThat(ReportWindows.inMonth(day, YearMonth.of(2026, 1))).isTrue();
        assertThat(ReportWindows.inMonth(day, YearMonth.of(2026, 2))).isFalse();
    }

    @Test
    void rejectsInvalidRangeAndPeriod() {
        assertThatThrownBy(() -> ReportWindows.requireRange(LocalDate.of(2026, 2, 2), LocalDate.of(2026, 2, 1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ReportWindows.requirePeriod("2026-13"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(ReportWindows.requirePeriod("2026-01")).isEqualTo(YearMonth.of(2026, 1));
    }

    @Test
    void distributorStaysActiveUntilExclusionDate() {
        LocalDate today = LocalDate.of(2026, 12, 4);
        assertThat(ReportWindows.isDistributorActive(null, today)).isTrue();
        assertThat(ReportWindows.isDistributorActive(today.plusDays(1), today)).isTrue();
        assertThat(ReportWindows.isDistributorActive(today, today)).isFalse();
        assertThat(ReportWindows.isDistributorActive(today.minusDays(1), today)).isFalse();
    }

    @Test
    void monthlyXmlGroupsDirectSalesApartFromDistributors() throws Exception {
        EnajenacionRow direct = EnajenacionRow.sale(
                "GRA0000350", LocalDate.of(2026, 1, 30), "Miranda",
                "ALPHA ENGINEER GROUP, C.A.", "J-504594369", true,
                BigDecimal.TEN, "Cliente Directo", "J-500602626");
        EnajenacionRow kinpe = EnajenacionRow.sale(
                "GRA0000310", LocalDate.of(2026, 1, 30), "Bolívar",
                "KINPE", "j502995781", false,
                BigDecimal.ONE, "Cliente Kinpe", "J-507708730");
        EnajenacionRow sameKinpe = EnajenacionRow.sale(
                "GRA0000317", LocalDate.of(2026, 1, 31), "Bolívar",
                "KINPE", "J-502995781", false,
                BigDecimal.ONE, "Otro", "J-503423986");
        EnajenacionRow blankRif = EnajenacionRow.sale(
                "GRA0000343", LocalDate.of(2026, 1, 29), "Zulia",
                "Sin rif", "", false,
                null, "Cliente", "J&294243762");

        MonthlyDeclaration declaration = MonthlyReportGroups.group(java.util.List.of(
                kinpe, direct, blankRif, sameKinpe));
        String xml = MonthlyReportXml.write(declaration, "2026-01");

        Document document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new java.io.ByteArrayInputStream(xml.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        Element root = document.getDocumentElement();
        assertThat(root.getTagName()).isEqualTo("Proveedor");
        assertThat(root.getAttribute("RIF_proveedor")).isEqualTo(AegManufacturerProfile.RIF);
        assertThat(root.getAttribute("Periodo_Declaracion")).isEqualTo("2026-01");

        NodeList directUsers = root.getChildNodes();
        Element firstUser = firstElement(root, "Usuario");
        assertThat(text(firstUser, "Numero_registro_maquina")).isEqualTo("GRA0000350");
        assertThat(text(firstUser, "Tipo_operacion")).isEqualTo("01");
        assertThat(text(firstUser, "Observaciones")).isEqualTo(MonthlyReportXml.OBSERVATION);

        NodeList distributors = root.getElementsByTagName("Distribuidor");
        assertThat(distributors.getLength()).isEqualTo(2);
        Element empty = (Element) distributors.item(0);
        Element kinpeGroup = (Element) distributors.item(1);
        assertThat(empty.getAttribute("Rif_distribuidor")).isEmpty();
        assertThat(text((Element) empty.getElementsByTagName("Usuario").item(0), "RIF_usuario"))
                .isEqualTo("J&294243762");
        assertThat(kinpeGroup.getAttribute("Rif_distribuidor")).isEqualTo("J-502995781");
        assertThat(kinpeGroup.getElementsByTagName("Usuario").getLength()).isEqualTo(2);
        assertThat(directUsers).isNotNull();
    }

    private static Element firstElement(Element parent, String name) {
        NodeList nodes = parent.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            if (nodes.item(i) instanceof Element element && name.equals(element.getTagName())) {
                return element;
            }
        }
        throw new AssertionError(name);
    }

    private static String text(Element parent, String tag) {
        return parent.getElementsByTagName(tag).item(0).getTextContent();
    }
}
