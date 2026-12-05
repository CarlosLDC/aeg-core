package com.aeg.core.commercial.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class EmittedInvoiceNumberRequest {

    @Size(max = 50, message = "El número de factura no puede superar los 50 caracteres.")
    private String numeroFactura;

    @Size(max = 50, message = "El número de control no puede superar los 50 caracteres.")
    private String nroControl;

    @DecimalMin(value = "0.0001", message = "La tasa BCV debe ser mayor a cero.")
    private BigDecimal tasaBcv;
}
