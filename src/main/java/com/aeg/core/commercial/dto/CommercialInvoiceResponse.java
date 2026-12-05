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
public class CommercialInvoiceResponse {

    private Long id;
    private String numeroFactura;
    private Long empresaId;
    private String empresaNombre;
    private String empresaRif;
    private Long clienteComercialId;
    private String clienteComercialNombre;
    private String modalidad;
    private String estadoCobro;
    private BigDecimal montoTotal;
    private BigDecimal remainingBalance;
    private OffsetDateTime createdAt;
    private long paymentCount;
    private BigDecimal paidAmountTotal;
    private long printerCount;
    private boolean completada;
    private boolean facturacionAutomatica;
    private BigDecimal montoMinimo;
    private Integer unidadesMinimas;
    private String estrategiaFacturacion;
    private String notas;
    private int unidadesTotales;
    private int unidadesDespachadas;
    private int unidadesFacturadas;
    private int unidadesEnConsignacion;
    private BigDecimal montoFacturado;
    private BigDecimal saldoPorFacturar;
    private boolean minimoCubierto;
    private boolean puedeDespachar;
    private long facturasEmitidasCount;
    private long facturasSinNumeroCount;
    private String etapaOperativa;
}
