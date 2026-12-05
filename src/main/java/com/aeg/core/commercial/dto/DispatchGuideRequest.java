package com.aeg.core.commercial.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class DispatchGuideRequest {

    @Size(max = 50, message = "El número de guía no puede superar los 50 caracteres.")
    private String nroGuia;

    private Long distributorId;

    @Size(max = 500, message = "Las notas no pueden superar los 500 caracteres.")
    private String notas;

    @NotEmpty(message = "La guía debe incluir al menos una impresora.")
    @Valid
    private List<DispatchGuideItemRequest> items;
}
