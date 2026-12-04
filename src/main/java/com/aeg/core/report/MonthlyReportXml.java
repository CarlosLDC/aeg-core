package com.aeg.core.report;

import com.aeg.core.fiscalbook.AegManufacturerProfile;
import com.aeg.core.report.ReportRows.DistributorGroup;
import com.aeg.core.report.ReportRows.MonthlyDeclaration;
import com.aeg.core.report.ReportRows.MonthlyUser;

public final class MonthlyReportXml {

    static final String OPERATION_TYPE = "01";
    static final String OBSERVATION = "Enajenación del Distribuidor al Usuario";

    private MonthlyReportXml() {
    }

    public static String write(MonthlyDeclaration declaration, String period) {
        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<Proveedor xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" RIF_proveedor=\"")
                .append(escape(AegManufacturerProfile.RIF))
                .append("\" Periodo_Declaracion=\"")
                .append(escape(period))
                .append("\">\n");
        for (MonthlyUser user : declaration.directUsers()) {
            appendUser(xml, user, "  ");
        }
        for (DistributorGroup group : declaration.distributors()) {
            xml.append("  <Distribuidor Rif_distribuidor=\"")
                    .append(escape(group.rif()))
                    .append("\">\n");
            for (MonthlyUser user : group.users()) {
                appendUser(xml, user, "    ");
            }
            xml.append("  </Distribuidor>\n");
        }
        xml.append("</Proveedor>\n");
        return xml.toString();
    }

    private static void appendUser(StringBuilder xml, MonthlyUser user, String indent) {
        xml.append(indent).append("<Usuario>\n");
        element(xml, indent + "  ", "RIF_usuario", user.rif());
        element(xml, indent + "  ", "Numero_registro_maquina", user.serial());
        element(xml, indent + "  ", "Fecha_operacion", ReportWindows.formatIso(user.operationDate()));
        element(xml, indent + "  ", "Tipo_operacion", OPERATION_TYPE);
        element(xml, indent + "  ", "Observaciones", OBSERVATION);
        xml.append(indent).append("</Usuario>\n");
    }

    private static void element(StringBuilder xml, String indent, String name, String value) {
        xml.append(indent).append('<').append(name).append('>')
                .append(escape(value))
                .append("</").append(name).append(">\n");
    }

    static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
