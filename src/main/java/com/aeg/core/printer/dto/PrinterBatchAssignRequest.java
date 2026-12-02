package com.aeg.core.printer.dto;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record PrinterBatchAssignRequest(
        @NotEmpty List<@NotNull @Positive Long> printerIds,
        @NotNull @Positive Long distributorId,
        Long existingOrderId,
        /** PAID | PENDING | CONSIGNMENT (obligatorio cuando existingOrderId es null). */
        @Size(max = 30) String condition,
        @Size(max = 30) String numeroFactura,
        @DecimalMin(value = "0.0", inclusive = true) BigDecimal montoTotal,
        List<@Valid AssignmentPaymentRequest> payments
) {
}
