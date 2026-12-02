package com.aeg.core.printer.dto;

import java.util.List;

public record PrinterBatchAssignResponse(
        Long orderId,
        String orderNumber,
        String orderModality,
        String orderCollectionStatus,
        boolean createdNewOrder,
        int assignedCount,
        int paymentsCreated,
        List<PrinterResponse> printers
) {
}
