package com.aeg.core.commercial.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmittedInvoiceResponse {

    private Long id;
    private Long facturaComercialId;
    private String numeroFactura;
    private String nroControl;
    private BigDecimal totalUsd;
    private BigDecimal tasaBcv;
    private String estado;
    private OffsetDateTime fechaEmision;
    private Long numberedById;
    private String numberedByName;
    private OffsetDateTime numberedAt;
    private List<EmittedInvoiceItemResponse> items;
}
