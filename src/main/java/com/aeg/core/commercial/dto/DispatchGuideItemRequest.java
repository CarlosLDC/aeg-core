package com.aeg.core.commercial.dto;

import jakarta.validation.constraints.NotNull;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class DispatchGuideItemRequest {

    @NotNull(message = "La impresora es obligatoria.")
    private Long impresoraId;

    @NotNull(message = "La línea de la orden es obligatoria.")
    private Long facturaComercialItemId;
}
