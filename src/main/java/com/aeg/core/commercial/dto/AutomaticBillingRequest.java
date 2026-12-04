package com.aeg.core.commercial.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class AutomaticBillingRequest {

    private Boolean enabled;

    @DecimalMin(value = "0.00", message = "El monto mínimo no puede ser negativo.")
    private BigDecimal montoMinimo;
}
