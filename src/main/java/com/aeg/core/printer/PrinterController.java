package com.aeg.core.printer;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.aeg.core.printer.dto.AssignableOrderOptionResponse;
import com.aeg.core.printer.dto.PrinterBatchAssignRequest;
import com.aeg.core.printer.dto.PrinterBatchAssignResponse;
import com.aeg.core.printer.dto.PrinterDeleteImpactResponse;
import com.aeg.core.printer.dto.PrinterDispositionRequest;
import com.aeg.core.printer.dto.PrinterEnajenacionAuthorizeRequest;
import com.aeg.core.printer.dto.PrinterEnajenacionTicketResponse;
import com.aeg.core.printer.dto.PrinterFirmwareQueryRequest;
import com.aeg.core.printer.dto.PrinterFirmwareQueryResponse;
import com.aeg.core.printer.dto.PrinterRequest;
import com.aeg.core.printer.dto.PrinterResponse;
import com.aeg.core.printer.dto.PrinterSoftwareUpdateRequest;
import com.aeg.core.tools.mqtt.BrokerMigrationService;

@RestController
@RequestMapping("/api/printers")
public class PrinterController {

    private final PrinterService service;
    private final BrokerMigrationService brokerMigrationService;

    public PrinterController(PrinterService service, BrokerMigrationService brokerMigrationService) {
        this.service = service;
        this.brokerMigrationService = brokerMigrationService;
    }

    @GetMapping
    public List<PrinterResponse> findAll() {
        return service.findAll();
    }

    @GetMapping("/{id}")
    public PrinterResponse findById(@PathVariable Long id) {
        return service.findById(id);
    }

    @GetMapping("/{id}/delete-impact")
    public PrinterDeleteImpactResponse deleteImpact(@PathVariable Long id) {
        return service.deleteImpact(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PrinterResponse create(@Valid @RequestBody PrinterRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    public PrinterResponse update(@PathVariable Long id, @Valid @RequestBody PrinterRequest request) {
        return service.update(id, request);
    }

    @GetMapping("/assignable-orders")
    public List<AssignableOrderOptionResponse> findAssignableOrders(@RequestParam Long distributorId) {
        return service.findAssignableOrders(distributorId);
    }

    @PostMapping("/assign-batch")
    public PrinterBatchAssignResponse assignBatch(@Valid @RequestBody PrinterBatchAssignRequest request) {
        return service.assignBatch(request);
    }

    @PatchMapping("/{id}/software")
    public PrinterResponse updateSoftware(
            @PathVariable Long id,
            @RequestBody(required = false) PrinterSoftwareUpdateRequest request) {
        Long softwareId = request != null ? request.softwareId() : null;
        return service.updateSoftware(id, softwareId);
    }

    @PostMapping("/{id}/enajenar")
    public PrinterResponse dispose(@PathVariable Long id, @Valid @RequestBody PrinterDispositionRequest request) {
        return service.dispose(id, request);
    }

    @PostMapping("/{id}/detener-enajenacion")
    public PrinterResponse stopEnajenacion(@PathVariable Long id) {
        return service.stopEnajenacion(id);
    }

    @PostMapping("/{id}/autorizar-enajenacion")
    public PrinterResponse authorizeEnajenacion(
            @PathVariable Long id,
            @Valid @RequestBody PrinterEnajenacionAuthorizeRequest request) {
        return service.authorizeEnajenacion(id, request);
    }

    @PostMapping("/query-firmware")
    public PrinterFirmwareQueryResponse queryFirmware(@Valid @RequestBody PrinterFirmwareQueryRequest request) {
        return brokerMigrationService.queryFirmwareByMac(request.macAddress(), request.modelId());
    }

    @GetMapping("/{id}/enajenacion-ticket")
    public PrinterEnajenacionTicketResponse previewEnajenacionTicket(
            @PathVariable Long id,
            @RequestParam Long clientId) {
        return service.previewEnajenacionTicket(id, clientId);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @PathVariable Long id,
            @RequestParam(defaultValue = "false") boolean force) {
        service.delete(id, force);
    }
}
