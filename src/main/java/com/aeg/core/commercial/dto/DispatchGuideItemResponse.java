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
    private Long modeloId;
    private String modeloCodigo;
    private Long facturaComercialItemId;
    private BigDecimal precioUnitario;
    private String printerStatus;
    private Boolean printerPaid;
    private boolean facturada;
    private String numeroFacturaEmitida;
}
