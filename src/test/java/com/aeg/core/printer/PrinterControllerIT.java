package com.aeg.core.printer;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import com.aeg.core.branch.Branch;
import com.aeg.core.branch.BranchRepository;
import com.aeg.core.client.Client;
import com.aeg.core.client.ClientRepository;
import com.aeg.core.commercial.FacturaComercial;
import com.aeg.core.commercial.FacturaComercialRepository;
import com.aeg.core.commercial.PagoComercialRepository;
import com.aeg.core.company.Company;
import com.aeg.core.company.CompanyRepository;
import com.aeg.core.company.ContributorType;
import com.aeg.core.distributor.Distributor;
import com.aeg.core.distributor.DistributorRepository;
import com.aeg.core.printer.dto.PrinterRequest;
import com.aeg.core.printermodel.PrinterModel;
import com.aeg.core.printermodel.PrinterModelRepository;
import com.aeg.core.software.Software;
import com.aeg.core.software.SoftwareRepository;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class PrinterControllerIT {

    private static final AtomicInteger SERIAL_SEQUENCE = new AtomicInteger(2000000);

    @LocalServerPort
    int port;

    @Autowired
    PrinterModelRepository modelRepository;

    @Autowired
    SoftwareRepository softwareRepository;

    @Autowired
    CompanyRepository companyRepository;

    @Autowired
    BranchRepository branchRepository;

    @Autowired
    ClientRepository clientRepository;

    @Autowired
    PrinterRepository printerRepository;

    @Autowired
    DistributorRepository distributorRepository;

    @Autowired
    FacturaComercialRepository facturaComercialRepository;

    @Autowired
    PagoComercialRepository pagoComercialRepository;

    @Autowired
    com.aeg.core.enajenacion.mqtt.EnajenacionPreconditionValidator enajenacionPreconditionValidator;

    @Test
    void createAndGetPrinter() throws Exception {
        Company company = new Company();
        company.setBusinessName("Printer IT Co");
        company.setRif("V55512340");
        company.setContributorType(ContributorType.ORDINARIO);
        company = companyRepository.save(company);

        Branch branch = new Branch();
        branch.setCompany(company);
        branch.setCity("City");
        branch.setState("State");
        branch = branchRepository.save(branch);

        Client testClient = new Client();
        testClient.setBranch(branch);
        testClient = clientRepository.save(testClient);

        PrinterModel model = new PrinterModel();
        model.setModelCode("TST-1");
        model.setPrice(new BigDecimal("0.00"));
        model = modelRepository.save(model);

        Software sw = new Software();
        sw.setName("Test SW");
        sw.setVersion("1.0");
        sw = softwareRepository.save(sw);

        PrinterRequest req = new PrinterRequest(
                model.getId(),
                sw.getId(),
                testClient.getId(),
                null,
                "ABC1234567",
                new BigDecimal("100.00"),
                Boolean.FALSE,
                OffsetDateTime.now(),
                "1.0.0",
                "AA:BB:CC:DD:EE:FF",
                PrinterStatus.LABORATORIO,
                null);
        String body = "{"
                + "\"modelId\":" + req.modelId() + ","
                + (req.softwareId() != null ? "\"softwareId\":" + req.softwareId() + "," : "")
                + "\"clientId\":" + req.clientId() + ","
                + "\"fiscalSerial\":\"ABC1234567\","
                + "\"finalSalePrice\":100.00,"
                + "\"paid\":false,"
                + "\"installationDate\":\"" + req.installationDate() + "\","
                + "\"versionFirmware\":\"1.0.0\","
                + "\"macAddress\":\"AA:BB:CC:DD:EE:FF\","
                + "\"status\":\"LABORATORIO\""
                + "}";

        var httpClient = java.net.http.HttpClient.newHttpClient();
        var reqHttp = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI.create("http://localhost:" + port + "/api/printers"))
                .header("Authorization", basicAuthHeader())
                .header("Content-Type", "application/json")
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString(body))
                .build();

        var res = httpClient.send(reqHttp, java.net.http.HttpResponse.BodyHandlers.ofString());
        assertThat(res.statusCode()).isEqualTo(201);
        assertThat(res.body()).contains("ABC1234567");
        assertThat(res.body()).contains("\"clientId\":" + testClient.getId());

        var listReq = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI.create("http://localhost:" + port + "/api/printers"))
                .header("Authorization", basicAuthHeader())
                .GET()
                .build();

        var listRes = httpClient.send(listReq, java.net.http.HttpResponse.BodyHandlers.ofString());
        assertThat(listRes.statusCode()).isEqualTo(200);
        assertThat(listRes.body()).contains("ABC1234567");
    }

    @Test
    void createRejectsDuplicateMacAddress() throws Exception {
        PrinterModel model = createPrinterModel();
        String mac = nextMacAddress();
        String firstBody = "{"
                + "\"modelId\":" + model.getId() + ","
                + "\"fiscalSerial\":\"" + nextFiscalSerial() + "\","
                + "\"paid\":false,"
                + "\"status\":\"laboratorio\","
                + "\"macAddress\":\"" + mac + "\""
                + "}";
        assertThat(postPrinter(firstBody).statusCode()).isEqualTo(201);

        String duplicateBody = "{"
                + "\"modelId\":" + model.getId() + ","
                + "\"fiscalSerial\":\"" + nextFiscalSerial() + "\","
                + "\"paid\":false,"
                + "\"status\":\"laboratorio\","
                + "\"macAddress\":\"" + mac + "\""
                + "}";
        var res = postPrinter(duplicateBody);
        assertThat(res.statusCode()).isEqualTo(409);
        assertThat(res.body()).containsIgnoringCase("MAC");
    }

    @Test
    void adminCanDisposeAssignedPaidPrinter() throws Exception {
        Client client = createClient();
        Printer printer = createPrinter(client, PrinterStatus.ASIGNADA, true);

        String body = sampleDispositionBody(client.getId());
        var res = postDispose(printer.getId(), body);

        assertThat(res.statusCode()).isEqualTo(200);
        assertThat(res.body()).contains("\"status\":\"asignada\"");
        assertThat(res.body()).contains("\"header\"");
        assertThat(res.body()).contains("\"trailer\"");
        Printer updated = printerRepository.findById(printer.getId()).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(PrinterStatus.ASIGNADA);
        assertThat(updated.getClientId()).isEqualTo(client.getId());
        assertThat(updated.getInstallationDate()).isNotNull();
        assertThat(updated.getHeader()).isNotNull();
        assertThat(updated.getHeader().lines()).contains("CARACAS, DISTRITO CAPITAL");
        assertThat(updated.getTrailer()).isNotNull();
    }

    @Test
    void disposeRejectsUnauthorizedEnConsignacionPrinter() throws Exception {
        Client client = createClient();
        Printer printer = createPrinter(client, PrinterStatus.EN_CONSIGNACION, false);

        var res = postDispose(printer.getId(), sampleDispositionBody(client.getId()));

        assertThat(res.statusCode()).isEqualTo(400);
        assertThat(printerRepository.findById(printer.getId()).orElseThrow().getStatus())
                .isEqualTo(PrinterStatus.EN_CONSIGNACION);
    }

    @Test
    void disposeAllowsAuthorizedEnConsignacionPrinter() throws Exception {
        Client client = createClient();
        Printer printer = createPrinter(client, PrinterStatus.EN_CONSIGNACION, false);
        printer.setEnajenacionAutorizada(true);
        printer.setCreditInstallments(4);
        printerRepository.save(printer);

        var res = postDispose(printer.getId(), sampleDispositionBody(client.getId()));

        assertThat(res.statusCode()).isEqualTo(200);
        Printer updated = printerRepository.findById(printer.getId()).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(PrinterStatus.EN_CONSIGNACION);
        assertThat(updated.getPaid()).isFalse();
        assertThat(updated.getClientId()).isEqualTo(client.getId());
        assertThat(updated.getHeader()).isNotNull();
        assertThat(updated.getTrailer()).isNotNull();
    }

    @Test
    void authorizeEnajenacionAllowsAdminForConsignmentPrinter() throws Exception {
        Client client = createClient();
        Printer printer = createPrinter(client, PrinterStatus.EN_CONSIGNACION, false);
        FacturaComercial invoice = createCommercialInvoice(
                client.getBranch().getCompany(),
                "FAC-IT-" + SERIAL_SEQUENCE.incrementAndGet(),
                "CONSIGNACION",
                "PENDIENTE_PAGO");

        var httpClient = java.net.http.HttpClient.newHttpClient();
        var request = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI.create("http://localhost:" + port + "/api/printers/" + printer.getId() + "/autorizar-enajenacion"))
                .header("Authorization", basicAuthHeader())
                .header("Content-Type", "application/json")
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString(
                        "{\"creditInstallments\":6,\"finalSalePrice\":500.00,\"facturaComercialId\":" + invoice.getId() + "}"))
                .build();
        var res = httpClient.send(request, java.net.http.HttpResponse.BodyHandlers.ofString());

        assertThat(res.statusCode()).isEqualTo(200);
        assertThat(res.body()).contains("\"facturaComercialId\":" + invoice.getId());
        assertThat(res.body()).contains("\"facturaComercialNumero\":\"" + invoice.getNumeroFactura() + "\"");
        assertThat(res.body()).contains("\"facturaComercialModalidad\":\"CONSIGNACION\"");
        assertThat(res.body()).contains("\"facturaComercialEstadoCobro\":\"PENDIENTE_PAGO\"");
        Printer updated = printerRepository.findById(printer.getId()).orElseThrow();
        assertThat(updated.getEnajenacionAutorizada()).isTrue();
        assertThat(updated.getCreditInstallments()).isEqualTo(6);
        assertThat(updated.getFinalSalePrice()).isEqualByComparingTo("500.00");
        assertThat(updated.getFacturaComercialId()).isEqualTo(invoice.getId());
        FacturaComercial unchangedInvoice = facturaComercialRepository.findById(invoice.getId()).orElseThrow();
        assertThat(unchangedInvoice.getModalidad()).isEqualTo("CONSIGNACION");
        assertThat(unchangedInvoice.getEstadoCobro()).isEqualTo("PENDIENTE_PAGO");
    }

    @Test
    void authorizeEnajenacionAllowsAdminCreatingNewCommercialInvoice() throws Exception {
        Client client = createClient();
        Company company = client.getBranch().getCompany();
        Printer printer = createPrinter(client, PrinterStatus.EN_CONSIGNACION, false);
        String invoiceNumber = "FAC-NEW-" + SERIAL_SEQUENCE.incrementAndGet();

        String body = "{"
                + "\"creditInstallments\":4,"
                + "\"finalSalePrice\":450.00,"
                + "\"newCommercialInvoice\":{"
                + "\"numeroFactura\":\"" + invoiceNumber + "\","
                + "\"empresaId\":" + company.getId() + ","
                + "\"modalidad\":\"VENTA\","
                + "\"estadoCobro\":\"PENDIENTE_PAGO\""
                + "}"
                + "}";

        var res = postAuthorizeEnajenacion(printer.getId(), body);

        assertThat(res.statusCode()).isEqualTo(200);
        assertThat(res.body()).contains("\"facturaComercialNumero\":\"" + invoiceNumber + "\"");
        Printer updated = printerRepository.findById(printer.getId()).orElseThrow();
        assertThat(updated.getEnajenacionAutorizada()).isTrue();
        assertThat(updated.getFacturaComercialId()).isNotNull();
        FacturaComercial createdInvoice = facturaComercialRepository.findById(updated.getFacturaComercialId()).orElseThrow();
        assertThat(createdInvoice.getNumeroFactura()).isEqualTo(invoiceNumber);
        assertThat(createdInvoice.getModalidad()).isEqualTo("VENTA");
        assertThat(createdInvoice.getEstadoCobro()).isEqualTo("PENDIENTE_PAGO");
    }

    @Test
    void authorizeEnajenacionRejectsMissingCommercialInvoice() throws Exception {
        Client client = createClient();
        Printer printer = createPrinter(client, PrinterStatus.EN_CONSIGNACION, false);

        var res = postAuthorizeEnajenacion(printer.getId(), "{\"creditInstallments\":4}");

        assertThat(res.statusCode()).isEqualTo(400);
        Printer unchanged = printerRepository.findById(printer.getId()).orElseThrow();
        assertThat(unchanged.getEnajenacionAutorizada()).isFalse();
        assertThat(unchanged.getFacturaComercialId()).isNull();
    }

    @Test
    void authorizeEnajenacionRejectsBothExistingAndNewCommercialInvoice() throws Exception {
        Client client = createClient();
        Company company = client.getBranch().getCompany();
        Printer printer = createPrinter(client, PrinterStatus.EN_CONSIGNACION, false);
        FacturaComercial invoice = createCommercialInvoice(
                company,
                "FAC-BOTH-" + SERIAL_SEQUENCE.incrementAndGet(),
                "VENTA",
                "PENDIENTE_PAGO");

        String body = "{"
                + "\"creditInstallments\":4,"
                + "\"facturaComercialId\":" + invoice.getId() + ","
                + "\"newCommercialInvoice\":{"
                + "\"numeroFactura\":\"FAC-DUP-" + SERIAL_SEQUENCE.incrementAndGet() + "\","
                + "\"empresaId\":" + company.getId() + ","
                + "\"modalidad\":\"VENTA\","
                + "\"estadoCobro\":\"PENDIENTE_PAGO\""
                + "}"
                + "}";

        var res = postAuthorizeEnajenacion(printer.getId(), body);

        assertThat(res.statusCode()).isEqualTo(400);
        assertThat(printerRepository.findById(printer.getId()).orElseThrow().getEnajenacionAutorizada()).isFalse();
    }

    @Test
    void authorizeEnajenacionRejectsNonConsignmentPrinter() throws Exception {
        Client client = createClient();
        Printer printer = createPrinter(client, PrinterStatus.ASIGNADA, true);
        FacturaComercial invoice = createCommercialInvoice(
                client.getBranch().getCompany(),
                "FAC-NC-" + SERIAL_SEQUENCE.incrementAndGet(),
                "VENTA",
                "PENDIENTE_PAGO");

        var res = postAuthorizeEnajenacion(
                printer.getId(),
                "{\"creditInstallments\":4,\"facturaComercialId\":" + invoice.getId() + "}");

        assertThat(res.statusCode()).isEqualTo(400);
    }

    @Test
    void markingCommercialInvoicePaidTransitionsCreditPrintersOnly() throws Exception {
        Client client = createClient();
        Company company = client.getBranch().getCompany();
        FacturaComercial invoice = createCommercialInvoice(
                company,
                "FAC-SETTLE-" + SERIAL_SEQUENCE.incrementAndGet(),
                "VENTA",
                "PENDIENTE_PAGO");

        Printer creditPrinter = createPrinter(client, PrinterStatus.A_CREDITO, false);
        creditPrinter.setFacturaComercial(invoice);
        creditPrinter = printerRepository.save(creditPrinter);

        Printer consignmentPrinter = createPrinter(client, PrinterStatus.EN_CONSIGNACION, false);
        consignmentPrinter.setFacturaComercial(invoice);
        consignmentPrinter = printerRepository.save(consignmentPrinter);

        var httpClient = java.net.http.HttpClient.newHttpClient();
        var markPaidReq = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI.create("http://localhost:" + port + "/api/commercial-invoices/" + invoice.getId() + "/mark-paid"))
                .header("Authorization", basicAuthHeader())
                .POST(java.net.http.HttpRequest.BodyPublishers.noBody())
                .build();
        var markPaidRes = httpClient.send(markPaidReq, java.net.http.HttpResponse.BodyHandlers.ofString());

        assertThat(markPaidRes.statusCode()).isEqualTo(200);
        assertThat(markPaidRes.body()).contains("\"estadoCobro\":\"PAGADO\"");
        Printer settledCredit = printerRepository.findById(creditPrinter.getId()).orElseThrow();
        assertThat(settledCredit.getStatus()).isEqualTo(PrinterStatus.ENAJENADA);
        assertThat(settledCredit.getPaid()).isTrue();
        Printer untouchedConsignment = printerRepository.findById(consignmentPrinter.getId()).orElseThrow();
        assertThat(untouchedConsignment.getStatus()).isEqualTo(PrinterStatus.EN_CONSIGNACION);
        assertThat(untouchedConsignment.getPaid()).isFalse();

        // Also verify POST /api/commercial-payments with markInvoiceAsPaid = true
        FacturaComercial secondInvoice = createCommercialInvoice(
                company,
                "FAC-PAY-SETTLE-" + SERIAL_SEQUENCE.incrementAndGet(),
                "VENTA",
                "PENDIENTE_PAGO");
        Printer secondCreditPrinter = createPrinter(client, PrinterStatus.A_CREDITO, false);
        secondCreditPrinter.setFacturaComercial(secondInvoice);
        secondCreditPrinter = printerRepository.save(secondCreditPrinter);

        String payBody = "{"
                + "\"facturaComercialId\":" + secondInvoice.getId() + ","
                + "\"metodoBanco\":\"ZELLE\","
                + "\"monto\":450.00,"
                + "\"referencia\":\"Z-IT-1\","
                + "\"markInvoiceAsPaid\":true"
                + "}";
        var payReq = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI.create("http://localhost:" + port + "/api/commercial-payments"))
                .header("Authorization", basicAuthHeader())
                .header("Content-Type", "application/json")
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString(payBody))
                .build();
        var payRes = httpClient.send(payReq, java.net.http.HttpResponse.BodyHandlers.ofString());

        assertThat(payRes.statusCode()).isEqualTo(201);
        assertThat(pagoComercialRepository.countByFacturaComercial_Id(secondInvoice.getId())).isEqualTo(1L);
        FacturaComercial updatedSecondInvoice = facturaComercialRepository.findById(secondInvoice.getId()).orElseThrow();
        assertThat(updatedSecondInvoice.getEstadoCobro()).isEqualTo("PAGADO");
        Printer settledSecond = printerRepository.findById(secondCreditPrinter.getId()).orElseThrow();
        assertThat(settledSecond.getStatus()).isEqualTo(PrinterStatus.ENAJENADA);
        assertThat(settledSecond.getPaid()).isTrue();
    }

    @Test
    void markingPaidMovesACreditoToEnajenada() throws Exception {
        Distributor distributor = createDistributor();
        Printer printer = createPrinterWithDistributor(distributor, PrinterStatus.A_CREDITO, false);

        String body = "{"
                + "\"modelId\":" + printer.getModelId() + ","
                + "\"fiscalSerial\":\"" + printer.getFiscalSerial() + "\","
                + "\"paid\":true,"
                + "\"status\":\"a_credito\","
                + "\"distributorId\":" + distributor.getId()
                + "}";

        var res = putPrinter(printer.getId(), body);

        assertThat(res.statusCode()).isEqualTo(200);
        assertThat(res.body()).contains("\"status\":\"enajenada\"");
        assertThat(res.body()).contains("\"paid\":true");
        Printer updated = printerRepository.findById(printer.getId()).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(PrinterStatus.ENAJENADA);
        assertThat(updated.getPaid()).isTrue();
    }

    @Test
    void unpaidAssignmentReconcilesToEnConsignacion() throws Exception {
        Distributor distributor = createDistributor();
        PrinterModel model = createPrinterModel();
        String body = "{"
                + "\"modelId\":" + model.getId() + ","
                + "\"fiscalSerial\":\"" + nextFiscalSerial() + "\","
                + "\"paid\":false,"
                + "\"status\":\"asignada\","
                + "\"distributorId\":" + distributor.getId()
                + "}";

        var res = postPrinter(body);

        assertThat(res.statusCode()).isEqualTo(201);
        assertThat(res.body()).contains("\"status\":\"en_consignacion\"");
    }

    @Test
    void markingPaidMovesEnConsignacionToAsignada() throws Exception {
        Distributor distributor = createDistributor();
        Printer printer = createPrinterWithDistributor(distributor, PrinterStatus.EN_CONSIGNACION, false);

        String body = "{"
                + "\"modelId\":" + printer.getModelId() + ","
                + "\"fiscalSerial\":\"" + printer.getFiscalSerial() + "\","
                + "\"paid\":true,"
                + "\"status\":\"en_consignacion\","
                + "\"distributorId\":" + distributor.getId()
                + "}";

        var res = putPrinter(printer.getId(), body);

        assertThat(res.statusCode()).isEqualTo(200);
        assertThat(res.body()).contains("\"status\":\"asignada\"");
        assertThat(printerRepository.findById(printer.getId()).orElseThrow().getStatus())
                .isEqualTo(PrinterStatus.ASIGNADA);
    }

    @Test
    void changingStatusToEnConsignacionAutomaticallySetsPaidFalseEvenIfPaidTrueInRequest() throws Exception {
        Distributor distributor = createDistributor();
        Printer printer = createPrinterWithDistributor(distributor, PrinterStatus.ASIGNADA, true);

        String body = "{"
                + "\"modelId\":" + printer.getModelId() + ","
                + "\"fiscalSerial\":\"" + printer.getFiscalSerial() + "\","
                + "\"paid\":true,"
                + "\"status\":\"en_consignacion\","
                + "\"distributorId\":" + distributor.getId()
                + "}";

        var res = putPrinter(printer.getId(), body);

        assertThat(res.statusCode()).isEqualTo(200);
        assertThat(res.body()).contains("\"status\":\"en_consignacion\"");
        assertThat(res.body()).contains("\"paid\":false");
        Printer updated = printerRepository.findById(printer.getId()).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(PrinterStatus.EN_CONSIGNACION);
        assertThat(updated.getPaid()).isFalse();
    }

    @Test
    void changingStatusToAsignadaAutomaticallySetsPaidTrue() throws Exception {
        Distributor distributor = createDistributor();
        Printer printer = createPrinterWithDistributor(distributor, PrinterStatus.EN_CONSIGNACION, false);

        String body = "{"
                + "\"modelId\":" + printer.getModelId() + ","
                + "\"fiscalSerial\":\"" + printer.getFiscalSerial() + "\","
                + "\"status\":\"asignada\","
                + "\"distributorId\":" + distributor.getId()
                + "}";

        var res = putPrinter(printer.getId(), body);

        assertThat(res.statusCode()).isEqualTo(200);
        assertThat(res.body()).contains("\"status\":\"asignada\"");
        assertThat(res.body()).contains("\"paid\":true");
        Printer updated = printerRepository.findById(printer.getId()).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(PrinterStatus.ASIGNADA);
        assertThat(updated.getPaid()).isTrue();
    }

    @Test
    void disposeRejectsPrinterThatIsNotAssigned() throws Exception {
        Client client = createClient();
        Printer printer = createPrinter(client, PrinterStatus.LABORATORIO, true);

        var res = postDispose(printer.getId(), sampleDispositionBody(client.getId()));

        assertThat(res.statusCode()).isEqualTo(400);
        assertThat(printerRepository.findById(printer.getId()).orElseThrow().getStatus())
                .isEqualTo(PrinterStatus.LABORATORIO);
    }

    @Test
    void adminCanUpdateTicketOnEnajenadaPaidPrinter() throws Exception {
        Client client = createClient();
        Printer printer = createPrinter(client, PrinterStatus.ENAJENADA, true);
        OffsetDateTime originalInstallationDate = OffsetDateTime.now().minusDays(5).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        printer.setInstallationDate(originalInstallationDate);
        printer = printerRepository.save(printer);

        var res = postDispose(printer.getId(), sampleDispositionBody(client.getId()));

        assertThat(res.statusCode()).isEqualTo(200);
        assertThat(res.body()).contains("\"status\":\"enajenada\"");
        assertThat(res.body()).contains("\"header\"");
        assertThat(res.body()).contains("\"trailer\"");
        Printer updated = printerRepository.findById(printer.getId()).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(PrinterStatus.ENAJENADA);
        assertThat(updated.getClientId()).isEqualTo(client.getId());
        assertThat(updated.getInstallationDate()).isEqualTo(originalInstallationDate);
        assertThat(updated.getHeader()).isNotNull();
        assertThat(updated.getHeader().lines()).contains("CARACAS, DISTRITO CAPITAL");
        assertThat(updated.getTrailer()).isNotNull();
    }

    @Test
    void disposeRejectsCompanyWithIncompleteRif() throws Exception {
        Client client = createClient();
        Company company = client.getBranch().getCompany();
        company.setRif("J-50826625");
        companyRepository.save(company);
        Printer printer = createPrinter(client, PrinterStatus.ASIGNADA, true);

        var res = postDispose(printer.getId(), sampleDispositionBody(client.getId()));

        assertThat(res.statusCode()).isEqualTo(400);
        assertThat(res.body()).contains("9 dígitos");
    }

    @Test
    void disposeRejectsMissingClientId() throws Exception {
        Client client = createClient();
        Printer printer = createPrinter(client, PrinterStatus.ASIGNADA, true);

        var res = postDispose(printer.getId(), "{}");

        assertThat(res.statusCode()).isEqualTo(400);
        assertThat(printerRepository.findById(printer.getId()).orElseThrow().getStatus())
                .isEqualTo(PrinterStatus.ASIGNADA);
    }

    @Test
    void adminCanClearClientWithoutChangingDistributorAssignmentStatus() throws Exception {
        Client client = createClient();
        Printer printer = createPrinter(client, PrinterStatus.ASIGNADA, true);

        String body = "{"
                + "\"modelId\":" + printer.getModelId() + ","
                + "\"fiscalSerial\":\"" + printer.getFiscalSerial() + "\","
                + "\"paid\":" + printer.getPaid() + ","
                + "\"status\":\"asignada\","
                + "\"clientId\":null"
                + "}";

        var res = putPrinter(printer.getId(), body);

        assertThat(res.statusCode()).isEqualTo(200);
        assertThat(res.body()).contains("\"clientId\":null");
        Printer updated = printerRepository.findById(printer.getId()).orElseThrow();
        assertThat(updated.getClientId()).isNull();
        assertThat(updated.getStatus()).isEqualTo(PrinterStatus.ASIGNADA);
    }

    @Test
    void adminCanRollbackEnajenadaPrinterToSinAsignar() throws Exception {
        Distributor distributor = createDistributor();
        Client client = createClient();
        Printer printer = createPrinterWithDistributor(distributor, PrinterStatus.ENAJENADA, true);
        printer.setClient(client);
        printer.setInstallationDate(java.time.OffsetDateTime.now());
        printer.setHeader(new com.aeg.core.printer.PrinterTicketSection(java.util.List.of("HEADER LINE")));
        printer.setTrailer(new com.aeg.core.printer.PrinterTicketSection(java.util.List.of("TRAILER LINE")));
        printer = printerRepository.save(printer);

        String body = "{"
                + "\"modelId\":" + printer.getModelId() + ","
                + "\"fiscalSerial\":\"" + printer.getFiscalSerial() + "\","
                + "\"paid\":false,"
                + "\"status\":\"sin_asignar\","
                + "\"distributorId\":null,"
                + "\"clientId\":null"
                + "}";

        var res = putPrinter(printer.getId(), body);

        assertThat(res.statusCode()).isEqualTo(200);
        Printer updated = printerRepository.findById(printer.getId()).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(PrinterStatus.SIN_ASIGNAR);
        assertThat(updated.getClientId()).isNull();
        assertThat(updated.getDistributorId()).isNull();
        assertThat(updated.getInstallationDate()).isNull();
        assertThat(updated.getHeader()).isNull();
        assertThat(updated.getTrailer()).isNull();
    }

    @Test
    void adminCanRollbackEnajenadaPrinterToAsignada() throws Exception {
        Distributor distributor = createDistributor();
        Client client = createClient();
        Printer printer = createPrinterWithDistributor(distributor, PrinterStatus.ENAJENADA, true);
        printer.setClient(client);
        printer.setInstallationDate(java.time.OffsetDateTime.now());
        printer.setHeader(new com.aeg.core.printer.PrinterTicketSection(java.util.List.of("HEADER LINE")));
        printer = printerRepository.save(printer);

        String body = "{"
                + "\"modelId\":" + printer.getModelId() + ","
                + "\"fiscalSerial\":\"" + printer.getFiscalSerial() + "\","
                + "\"paid\":true,"
                + "\"status\":\"asignada\","
                + "\"distributorId\":" + distributor.getId() + ","
                + "\"clientId\":null"
                + "}";

        var res = putPrinter(printer.getId(), body);

        assertThat(res.statusCode()).isEqualTo(200);
        Printer updated = printerRepository.findById(printer.getId()).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(PrinterStatus.ASIGNADA);
        assertThat(updated.getDistributorId()).isEqualTo(distributor.getId());
        assertThat(updated.getClientId()).isNull();
        assertThat(updated.getHeader()).isNull();
    }

    private static String sampleDispositionBody(Long clientId) {
        return "{"
                + "\"clientId\":" + clientId + ","
                + "\"header\":{\"lines\":[\"AV. PRINCIPAL\",\"CARACAS, DISTRITO CAPITAL\",\"CONTRIBUYENTE ORDINARIO\"]},"
                + "\"trailer\":{\"lines\":[\"PIE DE TICKET\"]}"
                + "}";
    }

    private java.net.http.HttpResponse<String> putPrinter(Long printerId, String body) throws Exception {
        var httpClient = java.net.http.HttpClient.newHttpClient();
        var request = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI.create("http://localhost:" + port + "/api/printers/" + printerId))
                .header("Authorization", basicAuthHeader())
                .header("Content-Type", "application/json")
                .PUT(java.net.http.HttpRequest.BodyPublishers.ofString(body))
                .build();
        return httpClient.send(request, java.net.http.HttpResponse.BodyHandlers.ofString());
    }

    private java.net.http.HttpResponse<String> postPrinter(String body) throws Exception {
        var httpClient = java.net.http.HttpClient.newHttpClient();
        var request = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI.create("http://localhost:" + port + "/api/printers"))
                .header("Authorization", basicAuthHeader())
                .header("Content-Type", "application/json")
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString(body))
                .build();
        return httpClient.send(request, java.net.http.HttpResponse.BodyHandlers.ofString());
    }

    private String basicAuthHeader() {
        String token = Base64.getEncoder()
                .encodeToString("segar12345@gmail.com:aeg-r1".getBytes(StandardCharsets.UTF_8));
        return "Basic " + token;
    }

    private java.net.http.HttpResponse<String> postDispose(Long printerId, String body) throws Exception {
        var httpClient = java.net.http.HttpClient.newHttpClient();
        var request = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI.create("http://localhost:" + port + "/api/printers/" + printerId + "/enajenar"))
                .header("Authorization", basicAuthHeader())
                .header("Content-Type", "application/json")
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString(body))
                .build();
        return httpClient.send(request, java.net.http.HttpResponse.BodyHandlers.ofString());
    }

    private Client createClient() {
        Company company = new Company();
        company.setBusinessName("Disposition IT Co " + SERIAL_SEQUENCE.incrementAndGet());
        company.setRif("V" + String.format("%09d", SERIAL_SEQUENCE.get()));
        company.setContributorType(ContributorType.ORDINARIO);
        company = companyRepository.save(company);

        Branch branch = new Branch();
        branch.setCompany(company);
        branch.setCity("Caracas");
        branch.setState("Distrito Capital");
        branch.setAddress("Av. Principal");
        branch = branchRepository.save(branch);

        Client client = new Client();
        client.setBranch(branch);
        return clientRepository.save(client);
    }

    private Printer createPrinter(Client client, PrinterStatus status, boolean paid) {
        PrinterModel model = createPrinterModel();

        Printer printer = new Printer();
        printer.setModel(model);
        printer.setClient(client);
        printer.setFiscalSerial(nextFiscalSerial());
        printer.setFinalSalePrice(new BigDecimal("100.00"));
        printer.setPaid(paid);
        printer.setStatus(status);
        printer.setMacAddress(nextMacAddress());
        return printerRepository.save(printer);
    }

    private Printer createPrinterWithDistributor(
            Distributor distributor,
            PrinterStatus status,
            boolean paid) {
        Printer printer = new Printer();
        printer.setModel(createPrinterModel());
        printer.setDistributor(distributor);
        printer.setFiscalSerial(nextFiscalSerial());
        printer.setFinalSalePrice(new BigDecimal("100.00"));
        printer.setPaid(paid);
        printer.setStatus(status);
        printer.setMacAddress(nextMacAddress());
        return printerRepository.save(printer);
    }

    @Test
    void createPrinterAutogeneratesEncryptionKey() throws Exception {
        PrinterModel model = createPrinterModel();
        String serial = nextFiscalSerial();
        String mac = nextMacAddress();
        String expectedKey = PrinterEncryptionKeyGenerator.generateKey(serial, mac);

        String body = "{"
                + "\"modelId\":" + model.getId() + ","
                + "\"fiscalSerial\":\"" + serial + "\","
                + "\"paid\":false,"
                + "\"status\":\"laboratorio\","
                + "\"macAddress\":\"" + mac + "\""
                + "}";

        var res = postPrinter(body);
        assertThat(res.statusCode()).isEqualTo(201);
        assertThat(res.body()).contains("\"encryptionKey\":\"" + expectedKey + "\"");
    }

    @Test
    void updatePrinterWithNewMacUpdatesEncryptionKey() throws Exception {
        PrinterModel model = createPrinterModel();
        String serial = nextFiscalSerial();
        String initialMac = nextMacAddress();
        String initialKey = PrinterEncryptionKeyGenerator.generateKey(serial, initialMac);

        String createBody = "{"
                + "\"modelId\":" + model.getId() + ","
                + "\"fiscalSerial\":\"" + serial + "\","
                + "\"paid\":false,"
                + "\"status\":\"laboratorio\","
                + "\"macAddress\":\"" + initialMac + "\""
                + "}";
        var createRes = postPrinter(createBody);
        assertThat(createRes.statusCode()).isEqualTo(201);
        assertThat(createRes.body()).contains("\"encryptionKey\":\"" + initialKey + "\"");

        com.fasterxml.jackson.databind.JsonNode root = new com.fasterxml.jackson.databind.ObjectMapper().readTree(createRes.body());
        long printerId = root.get("id").asLong();

        String updatedMac = nextMacAddress();
        String expectedUpdatedKey = PrinterEncryptionKeyGenerator.generateKey(serial, updatedMac);

        String updateBody = "{"
                + "\"modelId\":" + model.getId() + ","
                + "\"fiscalSerial\":\"" + serial + "\","
                + "\"paid\":false,"
                + "\"status\":\"laboratorio\","
                + "\"macAddress\":\"" + updatedMac + "\""
                + "}";

        var updateRes = putPrinter(printerId, updateBody);
        assertThat(updateRes.statusCode()).isEqualTo(200);
        assertThat(updateRes.body()).contains("\"encryptionKey\":\"" + expectedUpdatedKey + "\"");
    }

    @Test
    void updatePrinterAllowsReassigningAndClearingDistributorAndClient() throws Exception {
        Distributor distributor = createDistributor();
        Client client = createClient();
        Printer printer = createPrinterWithDistributor(distributor, PrinterStatus.ENAJENADA, true);

        String assignClientAndClearDistributorBody = "{"
                + "\"modelId\":" + printer.getModelId() + ","
                + "\"fiscalSerial\":\"" + printer.getFiscalSerial() + "\","
                + "\"paid\":true,"
                + "\"status\":\"enajenada\","
                + "\"clientId\":" + client.getId()
                + "}";

        var res = putPrinter(printer.getId(), assignClientAndClearDistributorBody);
        assertThat(res.statusCode()).isEqualTo(200);
        Printer updated = printerRepository.findById(printer.getId()).orElseThrow();
        assertThat(updated.getDistributorId()).isNull();
        assertThat(updated.getClientId()).isEqualTo(client.getId());
    }

    @Test
    void patchPrinterSoftwareUpdatesSoftwareId() throws Exception {
        Client client = createClient();
        Printer printer = createPrinter(client, PrinterStatus.ASIGNADA, true);

        Software sw = new Software();
        sw.setName("Patch SW " + SERIAL_SEQUENCE.incrementAndGet());
        sw.setVersion("2.0");
        sw = softwareRepository.save(sw);

        var res = patchPrinterSoftware(printer.getId(), "{\"softwareId\":" + sw.getId() + "}");
        assertThat(res.statusCode()).isEqualTo(200);

        Printer updated = printerRepository.findById(printer.getId()).orElseThrow();
        assertThat(updated.getSoftware()).isNotNull();
        assertThat(updated.getSoftware().getId()).isEqualTo(sw.getId());

        var clearRes = patchPrinterSoftware(printer.getId(), "{\"softwareId\":null}");
        assertThat(clearRes.statusCode()).isEqualTo(200);

        Printer cleared = printerRepository.findById(printer.getId()).orElseThrow();
        assertThat(cleared.getSoftware()).isNull();
    }

    @Test
    void stopEnajenacionResetsPrinterToAsignadaAndBlocksSubsequentPtrEnajenar() throws Exception {
        Distributor distributor = createDistributor();
        Client client = createClient();
        String mac = nextMacAddress();
        Printer printer = createPrinterWithDistributor(distributor, PrinterStatus.ASIGNADA, true);
        printer.setMacAddress(mac);
        printer.setClient(client);
        printer.setHeader(new PrinterTicketSection(java.util.List.of("CABECERA")));
        printer.setTrailer(new PrinterTicketSection(java.util.List.of("PIE")));
        printer.setInstallationDate(OffsetDateTime.now());
        printer = printerRepository.save(printer);

        var httpClient = java.net.http.HttpClient.newHttpClient();
        var request = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI.create("http://localhost:" + port + "/api/printers/" + printer.getId() + "/detener-enajenacion"))
                .header("Authorization", basicAuthHeader())
                .POST(java.net.http.HttpRequest.BodyPublishers.noBody())
                .build();
        var res = httpClient.send(request, java.net.http.HttpResponse.BodyHandlers.ofString());

        assertThat(res.statusCode()).isEqualTo(200);
        assertThat(res.body()).contains("\"status\":\"asignada\"");
        assertThat(res.body()).contains("\"hasTicketConfig\":false");

        Printer updated = printerRepository.findById(printer.getId()).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(PrinterStatus.ASIGNADA);
        assertThat(updated.getClient()).isNull();
        assertThat(updated.getHeader()).isNull();
        assertThat(updated.getTrailer()).isNull();
        assertThat(updated.getInstallationDate()).isNull();

        String compactMac = com.aeg.core.enajenacion.mqtt.MacAddressNormalizer.toCompactForm(mac);
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                enajenacionPreconditionValidator.validateAndBuildContext(
                        updated.getFiscalSerial(), compactMac, mac))
                .isInstanceOf(com.aeg.core.enajenacion.mqtt.EnajenacionProtocolException.class)
                .hasMessageContaining("no assigned client");
    }

    private java.net.http.HttpResponse<String> postAuthorizeEnajenacion(Long printerId, String body) throws Exception {
        var httpClient = java.net.http.HttpClient.newHttpClient();
        var request = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI.create("http://localhost:" + port + "/api/printers/" + printerId + "/autorizar-enajenacion"))
                .header("Authorization", basicAuthHeader())
                .header("Content-Type", "application/json")
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString(body))
                .build();
        return httpClient.send(request, java.net.http.HttpResponse.BodyHandlers.ofString());
    }

    private FacturaComercial createCommercialInvoice(
            Company company,
            String numeroFactura,
            String modalidad,
            String estadoCobro) {
        FacturaComercial invoice = new FacturaComercial();
        invoice.setCompany(company);
        invoice.setNumeroFactura(numeroFactura);
        invoice.setModalidad(modalidad);
        invoice.setEstadoCobro(estadoCobro);
        return facturaComercialRepository.save(invoice);
    }

    private java.net.http.HttpResponse<String> patchPrinterSoftware(Long printerId, String body) throws Exception {
        var httpClient = java.net.http.HttpClient.newHttpClient();
        var request = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI.create("http://localhost:" + port + "/api/printers/" + printerId + "/software"))
                .header("Authorization", basicAuthHeader())
                .header("Content-Type", "application/json")
                .method("PATCH", java.net.http.HttpRequest.BodyPublishers.ofString(body))
                .build();
        return httpClient.send(request, java.net.http.HttpResponse.BodyHandlers.ofString());
    }

    private PrinterModel createPrinterModel() {
        PrinterModel model = new PrinterModel();
        model.setModelCode("DSP-" + SERIAL_SEQUENCE.incrementAndGet());
        model.setPrice(new BigDecimal("0.00"));
        return modelRepository.save(model);
    }

    private Distributor createDistributor() {
        Company company = new Company();
        company.setBusinessName("Distributor IT Co " + SERIAL_SEQUENCE.incrementAndGet());
        company.setRif("V" + String.format("%09d", SERIAL_SEQUENCE.get()));
        company.setContributorType(ContributorType.ORDINARIO);
        company = companyRepository.save(company);

        Branch branch = new Branch();
        branch.setCompany(company);
        branch.setCity("Caracas");
        branch.setState("Distrito Capital");
        branch.setAddress("Av. Principal");
        branch.setIsDistributor(true);
        branch = branchRepository.save(branch);

        Distributor distributor = new Distributor();
        distributor.setBranch(branch);
        return distributorRepository.save(distributor);
    }

    private String nextFiscalSerial() {
        return "TST" + String.format("%07d", SERIAL_SEQUENCE.incrementAndGet() % 10000000);
    }

    private String nextMacAddress() {
        int value = SERIAL_SEQUENCE.incrementAndGet();
        return String.format("AA:BB:CC:%02X:%02X:%02X",
                (value >> 16) & 0xFF,
                (value >> 8) & 0xFF,
                value & 0xFF);
    }
}
