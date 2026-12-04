package com.aeg.core.sparepart.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SparePartRequest(
        @NotBlank @Size(max = 40) String code,
        @NotBlank @Size(max = 200) String description,
        @NotNull @Min(0) Integer quantity,
        @Size(max = 20) String unit,
        @Size(max = 500) String notes) {
}
