package com.aeg.core.commercial.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class CommercialPaymentRequest {

    @NotNull
    private Long facturaComercialId;

    @NotBlank
    @Size(max = 30)
    private String metodoBanco;

    @Size(max = 100)
    private String referencia;

    @DecimalMin(value = "0.0", inclusive = true)
    private BigDecimal monto;

    @DecimalMin(value = "0.0", inclusive = true)
    private BigDecimal montoOriginal;

    @Size(max = 10)
    private String moneda;

    @DecimalMin(value = "0.0001", inclusive = true)
    private BigDecimal tasaCambio;

    @Size(max = 100)
    private String cuentaDestino;

    private LocalDate fechaPago;

    @Size(max = 500)
    private String notas;

    private Boolean markInvoiceAsPaid;
}
