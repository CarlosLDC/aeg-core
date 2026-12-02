package com.aeg.core.printer;

import java.util.List;

import com.aeg.core.printer.dto.AssignableOrderOptionResponse;
import com.aeg.core.printer.dto.PrinterBatchAssignRequest;
import com.aeg.core.printer.dto.PrinterBatchAssignResponse;
import com.aeg.core.printer.dto.PrinterDeleteImpactResponse;
import com.aeg.core.printer.dto.PrinterDispositionRequest;
import com.aeg.core.printer.dto.PrinterEnajenacionAuthorizeRequest;
import com.aeg.core.printer.dto.PrinterEnajenacionTicketResponse;
import com.aeg.core.printer.dto.PrinterRequest;
import com.aeg.core.printer.dto.PrinterResponse;

public interface PrinterService {
    List<PrinterResponse> findAll();
    PrinterResponse findById(Long id);
    PrinterResponse create(PrinterRequest request);
    PrinterResponse update(Long id, PrinterRequest request);
    PrinterBatchAssignResponse assignBatch(PrinterBatchAssignRequest request);
    List<AssignableOrderOptionResponse> findAssignableOrders(Long distributorId);
    PrinterResponse updateSoftware(Long id, Long softwareId);
    PrinterResponse dispose(Long id, PrinterDispositionRequest request);
    PrinterResponse stopEnajenacion(Long id);
    PrinterResponse authorizeEnajenacion(Long id, PrinterEnajenacionAuthorizeRequest request);
    PrinterEnajenacionTicketResponse previewEnajenacionTicket(Long printerId, Long clientId);
    PrinterDeleteImpactResponse deleteImpact(Long id);
    void delete(Long id, boolean force);
}
