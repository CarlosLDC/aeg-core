package com.aeg.core.report;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Grilla fija del reporte semanal (Providencia 0141): región SENIAT y estado.
 * Las etiquetas coinciden con el formulario; la clave no lleva acentos.
 */
public final class VenezuelaStateRegions {

    public record RegionState(int regionNumber, String region, String stateLabel, String key) {
    }

    public static final List<RegionState> ROWS = List.of(
            row(1, "CAPITAL", "MIRANDA"),
            row(2, "CENTRAL", "ARAGUA"),
            row(2, "CENTRAL", "CARABOBO"),
            row(2, "CENTRAL", "COJEDES"),
            row(3, "CENTRO OCCIDENTAL", "LARA"),
            row(3, "CENTRO OCCIDENTAL", "PORTUGUESA"),
            row(3, "CENTRO OCCIDENTAL", "YARACUY"),
            row(4, "FALCÓN", "FALCON"),
            row(5, "GUAYANA", "BOLIVAR"),
            row(5, "GUAYANA", "AMAZONAS"),
            row(5, "GUAYANA", "DELTA AMACURO"),
            row(6, "INSULAR", "NUEVA ESPARTA"),
            row(7, "LIBERTADOR", "DISTRITO CAPITAL"),
            row(7, "LIBERTADOR", "LA GUAIRA"),
            row(8, "LOS ANDES", "BARINAS"),
            row(8, "LOS ANDES", "MÉRIDA"),
            row(8, "LOS ANDES", "TÁCHIRA"),
            row(8, "LOS ANDES", "TRUJILLO"),
            row(9, "LOS LLANOS", "GUÁRICO"),
            row(9, "LOS LLANOS", "APURE"),
            row(10, "NORORIENTAL", "MONAGAS"),
            row(10, "NORORIENTAL", "SUCRE"),
            row(10, "NORORIENTAL", "ANZOATEGUI"),
            row(11, "ZULIANA", "ZULIA"));

    private static final Map<String, RegionState> BY_KEY = index();

    private static final Map<String, String> ALIASES = Map.of(
            "VARGAS", "LA GUAIRA",
            "DTO CAPITAL", "DISTRITO CAPITAL",
            "DTTO CAPITAL", "DISTRITO CAPITAL",
            "DISTRITO FEDERAL", "DISTRITO CAPITAL",
            "DF", "DISTRITO CAPITAL",
            "NVA ESPARTA", "NUEVA ESPARTA",
            "DELTA DEL AMACURO", "DELTA AMACURO");

    private VenezuelaStateRegions() {
    }

    public static RegionState match(String raw) {
        String folded = fold(raw);
        if (folded.isEmpty()) {
            return null;
        }
        return BY_KEY.get(ALIASES.getOrDefault(folded, folded));
    }

    /** Etiqueta oficial si el estado se reconoce; si no, el texto original. */
    public static String displayState(String raw) {
        RegionState match = match(raw);
        if (match != null) {
            return match.stateLabel();
        }
        if (raw == null || raw.isBlank()) {
            return "SIN ESTADO";
        }
        return raw.trim();
    }

    /** Clave estable para agrupar estados que no están en la grilla. */
    public static String unmatchedLabel(String raw) {
        if (match(raw) != null) {
            return displayState(raw);
        }
        String folded = fold(raw);
        return folded.isEmpty() ? "SIN ESTADO" : folded;
    }

    static String fold(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String upper = Normalizer.normalize(raw, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toUpperCase(Locale.ROOT);
        String collapsed = upper.replaceAll("[^A-Z ]", " ").trim().replaceAll(" +", " ");
        if (collapsed.startsWith("ESTADO ")) {
            collapsed = collapsed.substring("ESTADO ".length()).trim();
        } else if (collapsed.startsWith("EDO ")) {
            collapsed = collapsed.substring("EDO ".length()).trim();
        }
        return collapsed;
    }

    private static RegionState row(int regionNumber, String region, String stateLabel) {
        return new RegionState(regionNumber, region, stateLabel, fold(stateLabel));
    }

    private static Map<String, RegionState> index() {
        Map<String, RegionState> map = new LinkedHashMap<>();
        for (RegionState row : ROWS) {
            map.put(row.key(), row);
        }
        return Map.copyOf(map);
    }
}
