package com.aeg.core.printer.dto;

import java.time.OffsetDateTime;

public record AssignableOrderOptionResponse(
        Long id,
        String numeroFactura,
        Long empresaId,
        String modalidad,
        String estadoCobro,
        long printerCount,
        OffsetDateTime createdAt
) {
}
