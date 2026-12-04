package com.aeg.core.report;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
public class SeniatReportController {

    static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final SeniatReportService service;

    public SeniatReportController(SeniatReportService service) {
        this.service = service;
    }

    @GetMapping("/settings")
    public ReportSettingsResponse settings() {
        return new ReportSettingsResponse(service.customsInventory());
    }

    @GetMapping("/weekly")
    public ResponseEntity<byte[]> weekly(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Integer customs) {
        String filename = "reporte-semanal-" + from + "_" + to + ".xlsx";
        return file(service.weekly(from, to, customs), filename, XLSX);
    }

    @GetMapping(value = "/monthly", produces = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<byte[]> monthly(@RequestParam String period) {
        return file(service.monthly(period), "reporte-mensual-" + period + ".xml", MediaType.APPLICATION_XML_VALUE);
    }

    @GetMapping("/seniat")
    public ResponseEntity<byte[]> seniat() {
        return file(service.seniat(), "reporte-seniat.xlsx", XLSX);
    }

    private static ResponseEntity<byte[]> file(byte[] body, String filename, String contentType) {
        ContentDisposition disposition = ContentDisposition.attachment().filename(filename).build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(body);
    }
}
