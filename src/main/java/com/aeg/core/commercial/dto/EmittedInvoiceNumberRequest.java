package com.aeg.core.commercial.dto;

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
}
