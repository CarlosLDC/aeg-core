package com.aeg.core.commercial;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.aeg.core.commercial.dto.AutomaticBillingRequest;
import com.aeg.core.commercial.dto.AutomaticBillingResponse;
import com.aeg.core.commercial.dto.BillingEvaluationResponse;
import com.aeg.core.commercial.dto.CommercialInvoiceItemRequest;
import com.aeg.core.commercial.dto.CommercialInvoiceItemResponse;
import com.aeg.core.commercial.dto.DispatchGuideRequest;
import com.aeg.core.commercial.dto.DispatchGuideResponse;
import com.aeg.core.commercial.dto.DispatchablePrinterResponse;
import com.aeg.core.commercial.dto.EmittedInvoiceNumberRequest;
import com.aeg.core.commercial.dto.EmittedInvoiceResponse;

@RestController
@RequestMapping("/api/commercial-invoices")
public class CommercialBillingController {

    private final CommercialInvoiceItemService itemService;
    private final DispatchGuideService dispatchGuideService;
    private final EmittedInvoiceService emittedInvoiceService;
    private final FacturacionAutomaticaService facturacionAutomaticaService;

    public CommercialBillingController(
            CommercialInvoiceItemService itemService,
            DispatchGuideService dispatchGuideService,
            EmittedInvoiceService emittedInvoiceService,
            FacturacionAutomaticaService facturacionAutomaticaService) {
        this.itemService = itemService;
        this.dispatchGuideService = dispatchGuideService;
        this.emittedInvoiceService = emittedInvoiceService;
        this.facturacionAutomaticaService = facturacionAutomaticaService;
    }

    @GetMapping("/{id}/items")
    public List<CommercialInvoiceItemResponse> listItems(@PathVariable Long id) {
        return itemService.list(id);
    }

    @PostMapping("/{id}/items")
    @ResponseStatus(HttpStatus.CREATED)
    public CommercialInvoiceItemResponse createItem(
            @PathVariable Long id,
            @Valid @RequestBody CommercialInvoiceItemRequest request) {
        return itemService.create(id, request);
    }

    @DeleteMapping("/{id}/items/{itemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteItem(@PathVariable Long id, @PathVariable Long itemId) {
        itemService.delete(id, itemId);
    }

    @GetMapping("/{id}/available-printers")
    public List<DispatchablePrinterResponse> listAvailablePrinters(@PathVariable Long id) {
        return dispatchGuideService.listAvailablePrinters(id);
    }

    @GetMapping("/{id}/dispatch-guides")
    public List<DispatchGuideResponse> listDispatchGuides(@PathVariable Long id) {
        return dispatchGuideService.list(id);
    }

    @PostMapping("/{id}/dispatch-guides")
    @ResponseStatus(HttpStatus.CREATED)
    public DispatchGuideResponse createDispatchGuide(
            @PathVariable Long id,
            @Valid @RequestBody DispatchGuideRequest request) {
        return dispatchGuideService.create(id, request);
    }

    @GetMapping("/{id}/emitted-invoices")
    public List<EmittedInvoiceResponse> listEmittedInvoices(@PathVariable Long id) {
        return emittedInvoiceService.list(id);
    }

    @PatchMapping("/{id}/emitted-invoices/{emittedId}")
    public EmittedInvoiceResponse updateEmittedInvoiceNumbers(
            @PathVariable Long id,
            @PathVariable Long emittedId,
            @Valid @RequestBody EmittedInvoiceNumberRequest request) {
        return emittedInvoiceService.updateNumbers(id, emittedId, request);
    }

    @PostMapping("/{id}/evaluate-billing")
    public BillingEvaluationResponse evaluateBilling(@PathVariable Long id) {
        return facturacionAutomaticaService.evaluar(id);
    }

    @PostMapping("/{id}/automatic-billing")
    public AutomaticBillingResponse updateAutomaticBilling(
            @PathVariable Long id,
            @Valid @RequestBody AutomaticBillingRequest request) {
        return facturacionAutomaticaService.actualizar(id, request);
    }
}
