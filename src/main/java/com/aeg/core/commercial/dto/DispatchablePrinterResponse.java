package com.aeg.core.commercial.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DispatchablePrinterResponse {

    private Long id;
    private String fiscalSerial;
    private Long modelId;
    private String modelCode;
    private String status;
    private Integer boxNumber;
    private boolean alreadyLinkedToOrder;
}
