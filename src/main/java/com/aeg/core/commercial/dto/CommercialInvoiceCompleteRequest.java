package com.aeg.core.commercial.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CommercialInvoiceCompleteRequest {

    @Size(max = 30, message = "El número de orden no puede superar los 30 caracteres.")
    private String numeroFactura;

    private Long empresaId;

    @DecimalMin(value = "0.00", message = "El monto total no puede ser negativo.")
    private BigDecimal montoTotal;
}
