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
public class AutomaticBillingResponse {

    private Long facturaComercialId;
    private boolean facturacionAutomatica;
    private BigDecimal montoMinimo;
    private Integer unidadesMinimas;
    private String estrategiaFacturacion;
}
