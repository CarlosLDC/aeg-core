package com.aeg.core.commercial.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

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

    @Min(value = 0, message = "Las unidades mínimas no pueden ser negativas.")
    private Integer unidadesMinimas;

    @Size(max = 20, message = "La estrategia de facturación no es válida.")
    private String estrategiaFacturacion;
}
