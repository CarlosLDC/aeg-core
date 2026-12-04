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
public class DispatchGuideItemResponse {

    private Long id;
    private Long impresoraId;
    private String serialFiscal;
    private Long facturaComercialItemId;
    private BigDecimal precioUnitario;
}
