package com.aeg.core.commercial.dto;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CommercialInvoiceRequest {

    @Size(max = 30, message = "El número de orden no puede superar los 30 caracteres.")
    private String numeroFactura;

    @NotNull(message = "La empresa es obligatoria.")
    private Long empresaId;

    @Size(max = 30, message = "La modalidad no puede superar los 30 caracteres.")
    private String modalidad;

    @Size(max = 30, message = "El estado de cobro no puede superar los 30 caracteres.")
    private String estadoCobro;

    @DecimalMin(value = "0.00", message = "El monto total no puede ser negativo.")
    private BigDecimal montoTotal;

    @DecimalMin(value = "0.00", message = "El monto mínimo no puede ser negativo.")
    private BigDecimal montoMinimo;

    @Min(value = 0, message = "Las unidades mínimas no pueden ser negativas.")
    private Integer unidadesMinimas;

    private Boolean facturacionAutomatica;

    @Size(max = 20, message = "La estrategia de facturación no es válida.")
    private String estrategiaFacturacion;

    @Size(max = 1000, message = "Las notas no pueden superar los 1000 caracteres.")
    private String notas;

    @Valid
    private List<CommercialInvoiceItemRequest> items;
}
