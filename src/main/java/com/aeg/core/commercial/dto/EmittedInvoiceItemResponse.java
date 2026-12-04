package com.aeg.core.commercial.dto;

import java.math.BigDecimal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmittedInvoiceItemResponse {

    private Long id;
    private Long guiaDespachoItemId;
    private String serialFiscal;
    private BigDecimal precioUnitario;
}
