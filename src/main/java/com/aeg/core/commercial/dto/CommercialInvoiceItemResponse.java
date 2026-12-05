package com.aeg.core.commercial.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CommercialInvoiceItemResponse {

    private Long id;
    private Long facturaComercialId;
    private Long modeloId;
    private String modeloCodigo;
    private int cantidad;
    private BigDecimal precioUnitario;
    private long unidadesDespachadas;
    private long unidadesPendientes;
    private OffsetDateTime createdAt;
}
