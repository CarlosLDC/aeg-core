package com.aeg.core.commercial.dto;

import java.math.BigDecimal;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BillingEvaluationResponse {

    private Long facturaComercialId;
    private boolean facturacionAutomatica;
    private boolean emitida;
    private BigDecimal saldoDisponibleUsd;
    private Long facturaEmitidaId;
    private BigDecimal totalUsd;
    private List<String> seriales;
}
