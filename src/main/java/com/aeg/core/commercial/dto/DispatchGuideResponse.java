package com.aeg.core.commercial.dto;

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
public class DispatchGuideResponse {

    private Long id;
    private Long facturaComercialId;
    private String nroGuia;
    private OffsetDateTime fechaDespacho;
    private String estado;
    private Long distributorId;
    private String distributorName;
    private Long createdById;
    private String createdByName;
    private String notas;
    private List<DispatchGuideItemResponse> items;
    private BillingEvaluationResponse facturacion;
}
