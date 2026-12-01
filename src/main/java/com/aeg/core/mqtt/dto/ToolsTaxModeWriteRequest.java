package com.aeg.core.mqtt.dto;

import jakarta.validation.constraints.NotNull;

public record ToolsTaxModeWriteRequest(
        @NotNull Long printerId,
        @NotNull Boolean taxIncluded) {}
