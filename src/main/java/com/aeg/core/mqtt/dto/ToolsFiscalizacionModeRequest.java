package com.aeg.core.mqtt.dto;

import jakarta.validation.constraints.NotNull;

public record ToolsFiscalizacionModeRequest(@NotNull Long printerId, @NotNull Boolean enabled) {}
