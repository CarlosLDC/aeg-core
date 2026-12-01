package com.aeg.core.mqtt.dto;

import java.util.List;

public record ToolsTaxModeReadResponse(
        boolean success,
        String message,
        Boolean taxIncluded,
        List<Integer> rates) {

    public static ToolsTaxModeReadResponse ok(boolean taxIncluded, List<Integer> rates) {
        return new ToolsTaxModeReadResponse(true, null, taxIncluded, rates);
    }

    public static ToolsTaxModeReadResponse error(String message) {
        return new ToolsTaxModeReadResponse(false, message, null, List.of());
    }
}
