package com.aeg.core.sparepart.dto;

public record SparePartResponse(
        Long id,
        String code,
        String description,
        int quantity,
        String unit,
        String notes) {
}
