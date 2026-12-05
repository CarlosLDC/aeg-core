package com.aeg.core.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.aeg.core.branch.Branch;
import com.aeg.core.branch.BranchOrganizationRole;
import com.aeg.core.branch.BranchRepository;
import com.aeg.core.client.Client;
import com.aeg.core.client.ClientRepository;
import com.aeg.core.company.Company;
import com.aeg.core.company.CompanyRepository;
import com.aeg.core.company.ContributorType;
import com.aeg.core.distributor.Distributor;
import com.aeg.core.distributor.DistributorRepository;
import com.aeg.core.mqtt.MqttConnectionProbeService;
import com.aeg.core.mqtt.MqttService;
import com.aeg.core.printer.Printer;
import com.aeg.core.printer.PrinterRepository;
import com.aeg.core.printer.PrinterStatus;
import com.aeg.core.servicecenter.ServiceCenter;
import com.aeg.core.servicecenter.ServiceCenterRepository;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.mqtt.broker-url=tcp://localhost:1883",
                "app.mqtt.client-id=test-role-perms",
                "app.mqtt.default-topic=aeg/test",
                "app.security.admin.name=Test Admin",
                "app.security.admin.username=admin@test.local",
                "app.security.admin.password=admin-pass",
                "app.annual-inspection.qr.secret=AeGsGrAsFeCh2024"
        })
class RolePermissionsIT {

    private static final String PASS = "test-pass";

    @LocalServerPort
    int port;

    @Autowired
    UserRepository userRepository;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    CompanyRepository companyRepository;

    @Autowired
    BranchRepository branchRepository;

    @Autowired
    ClientRepository clientRepository;

    @Autowired
    DistributorRepository distributorRepository;

    @Autowired
    ServiceCenterRepository serviceCenterRepository;

    @Autowired
    PrinterRepository printerRepository;

    @MockitoBean
    MqttService mqttService;

    @MockitoBean
    MqttConnectionProbeService mqttConnectionProbeService;

    static Long sharedPrinterId;
    static Long sharedDistributorUserId;
    static Long sharedServiceCenterTechnicianUserId;
    static Long sharedServiceCenterId;

    Long printerId;
    Long distributorUserId;
    Long serviceCenterTechnicianUserId;
    Long serviceCenterId;

    @BeforeEach
    void seedFixtures() throws Exception {
        if (sharedPrinterId != null) {
            printerId = sharedPrinterId;
            distributorUserId = sharedDistributorUserId;
            serviceCenterTechnicianUserId = sharedServiceCenterTechnicianUserId;
            serviceCenterId = sharedServiceCenterId;
            return;
        }
        Company company = new Company();
        company.setBusinessName("Role Perm Co");
        company.setRif("V55599901");
        company.setContributorType(ContributorType.ORDINARIO);
        company = companyRepository.save(company);

        Branch distributorBranch = new Branch();
        distributorBranch.setCompany(company);
        distributorBranch.setCity("Caracas");
        distributorBranch.setState("Distrito Capital");
        distributorBranch.setOrganizationRole(BranchOrganizationRole.DISTRIBUTOR);
        distributorBranch.setIsDistributor(true);
        distributorBranch = branchRepository.save(distributorBranch);

        Distributor distributor = new Distributor();
        distributor.setBranch(distributorBranch);
        distributor = distributorRepository.save(distributor);

        Client client = new Client();
        client.setBranch(distributorBranch);
        client.setDistributorId(distributor.getId());
        client = clientRepository.save(client);

        Printer printer = new Printer();
        printer.setFiscalSerial("RP1234567");
        printer.setStatus(PrinterStatus.ASIGNADA);
        printer.setPaid(Boolean.FALSE);
        printer.setClient(client);
        printer.setDistributor(distributor);
        printer = printerRepository.save(printer);
        printerId = printer.getId();

        Branch serviceBranch = new Branch();
        serviceBranch.setCompany(company);
        serviceBranch.setCity("Valencia");
        serviceBranch.setState("Carabobo");
        serviceBranch.setOrganizationRole(BranchOrganizationRole.SERVICE_CENTER);
        serviceBranch.setIsServiceCenter(true);
        serviceBranch = branchRepository.save(serviceBranch);

        ServiceCenter serviceCenter = new ServiceCenter();
        serviceCenter.setBranch(serviceBranch);
        serviceCenter = serviceCenterRepository.save(serviceCenter);
        serviceCenterId = serviceCenter.getId();

        User distributorUser = ensureUser(
                "distributor@test.local",
                Role.DISTRIBUTOR,
                distributor.getId(),
                null,
                "V11111111");
        User serviceCenterTechnician = ensureUser(
                "sc-tech@test.local",
                Role.TECHNICIAN,
                null,
                serviceBranch.getId(),
                "V33333333");

        distributorUserId = distributorUser.getId();
        serviceCenterTechnicianUserId = serviceCenterTechnician.getId();

        sharedPrinterId = printerId;
        sharedDistributorUserId = distributorUserId;
        sharedServiceCenterTechnicianUserId = serviceCenterTechnicianUserId;
        sharedServiceCenterId = serviceCenterId;
    }

    @Test
    void fieldRolesCanAccessToolsMqttEndpoints() throws Exception {
        String distributorToken = tokenFor("distributor@test.local");

        var adminPublish = post(
                "/api/mqtt/publish",
                "{\"topic\":\"test\",\"payload\":{}}",
                distributorToken);
        assertThat(adminPublish.statusCode()).isEqualTo(403);

        var toolsStatus = post(
                "/api/mqtt/tools/status",
                "{\"printerId\":" + printerId + "}",
                distributorToken);
        assertThat(toolsStatus.statusCode()).isNotEqualTo(403);

        var testInvoice = post(
                "/api/mqtt/tools/test-documents/invoice",
                "{\"printerId\":" + printerId + "}",
                distributorToken);
        assertThat(testInvoice.statusCode()).isNotEqualTo(403);
    }

    @Test
    void fieldRolesCanAccessAnnualInspectionMqttEndpoints() throws Exception {
        String distributorToken = tokenFor("distributor@test.local");
        String technicianToken = tokenFor("sc-tech@test.local");

        var adminMqtt = post(
                "/api/mqtt/publish",
                "{\"topic\":\"test\",\"payload\":{}}",
                distributorToken);
        assertThat(adminMqtt.statusCode()).isEqualTo(403);

        var distributorStaInf = post(
                "/api/mqtt/annual-inspection/sta-inf",
                "{\"printerId\":" + printerId + "}",
                distributorToken);
        assertThat(distributorStaInf.statusCode()).isNotEqualTo(403);

        var technicianStaInf = post(
                "/api/mqtt/annual-inspection/sta-inf",
                "{\"printerId\":" + printerId + "}",
                technicianToken);
        assertThat(technicianStaInf.statusCode()).isNotEqualTo(403);

        var verifyQr = post(
                "/api/mqtt/annual-inspection/verify-qr",
                "{\"printerId\":" + printerId + ",\"qrCodigo\":\"invalid\",\"registroImpresora\":\"GRA1\"}",
                technicianToken);
        assertThat(verifyQr.statusCode()).isNotEqualTo(403);
    }

    @Test
    void distributorCannotCreateTechnicalServiceButCanCreateAnnualInspection() throws Exception {
        String token = tokenFor("distributor@test.local");

        var technicalService = post("/api/technical-services", minimalTechnicalServiceBody(serviceCenterTechnicianUserId), token);
        assertThat(technicalService.statusCode()).isEqualTo(403);

        var inspection = post(
                "/api/annual-inspections",
                minimalAnnualInspectionBody(distributorUserId),
                token);
        assertThat(inspection.statusCode()).isEqualTo(201);
    }

    @Test
    void serviceCenterTechnicianCanCreateTechnicalServiceAndAnnualInspection() throws Exception {
        String token = tokenFor("sc-tech@test.local");

        var technicalService = post(
                "/api/technical-services",
                minimalTechnicalServiceBody(serviceCenterTechnicianUserId),
                token);
        assertThat(technicalService.statusCode()).isEqualTo(201);
        assertThat(technicalService.body()).contains("\"userId\":" + serviceCenterTechnicianUserId);

        var inspection = post(
                "/api/annual-inspections",
                minimalAnnualInspectionBody(serviceCenterTechnicianUserId),
                token);
        assertThat(inspection.statusCode()).isEqualTo(201);
    }

    @Test
    void adminCanCreateTechnicalServiceSigningAsSelf() throws Exception {
        User admin = userRepository.findByUsername("admin@test.local").orElseThrow();
        String token = tokenFor("admin@test.local");

        var technicalService = post(
                "/api/technical-services",
                minimalTechnicalServiceBodyWithoutServiceCenter(admin.getId()),
                token);
        assertThat(technicalService.statusCode()).isEqualTo(201);
        assertThat(technicalService.body()).contains("\"userId\":" + admin.getId());
    }

    @Test
    void adminCanCreateAnnualInspectionAsSelf() throws Exception {
        User admin = userRepository.findByUsername("admin@test.local").orElseThrow();
        String token = tokenFor("admin@test.local");

        var inspection = post(
                "/api/annual-inspections",
                minimalAnnualInspectionBody(admin.getId()),
                token);
        assertThat(inspection.statusCode()).isEqualTo(201);
        assertThat(inspection.body()).contains("\"userId\":" + admin.getId());
    }

    @Test
    void enforcesPatchSoftwarePostOperationalAndCrossTenantAnnualInspectionGuards() throws Exception {
        ensureUser("seniat-perm@test.local", Role.SENIAT, null, null, null);
        String seniatToken = tokenFor("seniat-perm@test.local");
        String technicianToken = tokenFor("sc-tech@test.local");
        String distributorToken = tokenFor("distributor@test.local");

        var seniatPatch = patch(
                "/api/printers/" + printerId + "/software",
                "{\"softwareId\":null}",
                seniatToken);
        assertThat(seniatPatch.statusCode()).isEqualTo(403);

        var techPatch = patch(
                "/api/printers/" + printerId + "/software",
                "{\"softwareId\":null}",
                technicianToken);
        assertThat(techPatch.statusCode()).isEqualTo(403);

        var distCreateDistributor = post(
                "/api/distributors",
                "{\"branchId\":999999}",
                distributorToken);
        assertThat(distCreateDistributor.statusCode()).isEqualTo(403);

        var distCreateServiceCenter = post(
                "/api/service-centers",
                "{\"branchId\":999999}",
                distributorToken);
        assertThat(distCreateServiceCenter.statusCode()).isEqualTo(403);

        Company otherCompany = new Company();
        otherCompany.setBusinessName("Other Dist Co");
        otherCompany.setRif("V88877766");
        otherCompany.setContributorType(ContributorType.ORDINARIO);
        otherCompany = companyRepository.save(otherCompany);

        Branch otherBranch = new Branch();
        otherBranch.setCompany(otherCompany);
        otherBranch.setCity("Maracay");
        otherBranch.setState("Aragua");
        otherBranch.setOrganizationRole(BranchOrganizationRole.DISTRIBUTOR);
        otherBranch.setIsDistributor(true);
        otherBranch = branchRepository.save(otherBranch);

        Distributor otherDistributor = new Distributor();
        otherDistributor.setBranch(otherBranch);
        otherDistributor = distributorRepository.save(otherDistributor);

        Client otherClient = new Client();
        otherClient.setBranch(otherBranch);
        otherClient.setDistributorId(otherDistributor.getId());
        otherClient = clientRepository.save(otherClient);

        Printer otherPrinter = new Printer();
        otherPrinter.setFiscalSerial("RP9998887");
        otherPrinter.setMacAddress("AA:BB:CC:DD:EE:01");
        otherPrinter.setStatus(PrinterStatus.ENAJENADA);
        otherPrinter.setPaid(Boolean.TRUE);
        otherPrinter.setClient(otherClient);
        otherPrinter.setDistributor(otherDistributor);
        otherPrinter = printerRepository.save(otherPrinter);

        var crossTenantStaInf = post(
                "/api/mqtt/annual-inspection/sta-inf",
                "{\"printerId\":" + otherPrinter.getId() + "}",
                distributorToken);
        assertThat(crossTenantStaInf.statusCode()).isEqualTo(403);
    }

    @Test
    void financeRoleCanReadOrderRelatedEntitiesAndCannotMutateThem() throws Exception {
        ensureUser("finance-perm@test.local", Role.FINANCE, null, null, null);
        var financeLogin = login("finance-perm@test.local", PASS, "CORE_ADMIN");
        assertThat(financeLogin.statusCode()).isEqualTo(200);
        Matcher matcher = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(financeLogin.body());
        assertThat(matcher.find()).isTrue();
        String financeToken = matcher.group(1);

        // Lectura permitida en entidades relacionadas con Orden
        assertThat(get("/api/companies", financeToken).statusCode()).isEqualTo(200);
        assertThat(get("/api/branches", financeToken).statusCode()).isEqualTo(200);
        assertThat(get("/api/distributors", financeToken).statusCode()).isEqualTo(200);
        assertThat(get("/api/clients", financeToken).statusCode()).isEqualTo(200);
        assertThat(get("/api/service-centers", financeToken).statusCode()).isEqualTo(200);
        assertThat(get("/api/printers", financeToken).statusCode()).isEqualTo(200);
        assertThat(get("/api/printers/" + printerId, financeToken).statusCode()).isEqualTo(200);
        assertThat(get("/api/printers/" + printerId + "/credit-payments", financeToken).statusCode()).isEqualTo(200);
        assertThat(get("/api/printer-models", financeToken).statusCode()).isEqualTo(200);
        assertThat(get("/api/inventory-boxes", financeToken).statusCode()).isEqualTo(200);
        assertThat(get("/api/commercial-invoices", financeToken).statusCode()).isEqualTo(200);
        assertThat(get("/api/commercial-payments", financeToken).statusCode()).isEqualTo(200);

        // Mutaciones fuera de comercial bloqueadas (403)
        assertThat(post("/api/companies", "{\"businessName\":\"X\",\"rif\":\"J99999999\",\"contributorType\":\"ORDINARIO\"}", financeToken).statusCode()).isEqualTo(403);
        assertThat(post("/api/branches", "{\"companyId\":1,\"city\":\"Caracas\",\"state\":\"DC\",\"address\":\"Av 1\"}", financeToken).statusCode()).isEqualTo(403);
        assertThat(put("/api/printers/" + printerId, "{\"fiscalSerial\":\"RP1234567\",\"status\":\"ASIGNADA\"}", financeToken).statusCode()).isEqualTo(403);
        assertThat(delete("/api/printers/" + printerId, financeToken).statusCode()).isEqualTo(403);
        assertThat(patch("/api/printers/" + printerId + "/credit-plan", "{\"creditInstallments\":3}", financeToken).statusCode()).isEqualTo(403);

        // Endpoints operativos/auditoria/admin bloqueados (403)
        assertThat(get("/api/seals", financeToken).statusCode()).isEqualTo(403);
        assertThat(get("/api/technical-services", financeToken).statusCode()).isEqualTo(403);
        assertThat(get("/api/annual-inspections", financeToken).statusCode()).isEqualTo(403);
        assertThat(get("/api/fiscal-books/printers", financeToken).statusCode()).isEqualTo(403);
        assertThat(get("/api/admin/users", financeToken).statusCode()).isEqualTo(403);

        // Finanzas no crea guías de despacho (tarea de Soporte/Admin)
        assertThat(post("/api/commercial-invoices/1/dispatch-guides", "{\"items\":[]}", financeToken).statusCode())
                .isEqualTo(403);
    }

    @Test
    void supportRoleCanReadOrdersAndCreateDispatchGuidesButCannotManageOrdersOrPayments() throws Exception {
        ensureUser("support-perm@test.local", Role.SUPPORT, null, null, null);
        var supportLogin = login("support-perm@test.local", PASS, "CORE_ADMIN");
        assertThat(supportLogin.statusCode()).isEqualTo(200);
        Matcher matcher = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(supportLogin.body());
        assertThat(matcher.find()).isTrue();
        String supportToken = matcher.group(1);

        // Soporte puede consultar órdenes y acceder a crear guías (sin 403)
        assertThat(get("/api/commercial-invoices", supportToken).statusCode()).isEqualTo(200);
        assertThat(post("/api/commercial-invoices/999999/dispatch-guides", "{\"items\":[{\"impresoraId\":1,\"facturaComercialItemId\":1}]}", supportToken).statusCode())
                .isNotEqualTo(403);

        // Soporte NO puede crear/modificar órdenes, pagos ni numerar facturas emitidas
        assertThat(post("/api/commercial-invoices", "{\"empresaId\":1}", supportToken).statusCode()).isEqualTo(403);
        assertThat(get("/api/commercial-payments", supportToken).statusCode()).isEqualTo(403);
        assertThat(post("/api/commercial-payments", "{\"facturaComercialId\":1,\"metodoBanco\":\"ZELLE\"}", supportToken).statusCode()).isEqualTo(403);
        assertThat(patch("/api/commercial-invoices/1/emitted-invoices/1", "{\"numeroFactura\":\"F-1\"}", supportToken).statusCode()).isEqualTo(403);
    }

    private User ensureUser(
            String username,
            Role role,
            Long distributorId,
            Long branchId,
            String nationalId) {
        return userRepository.findByUsername(username).orElseGet(() -> userRepository.save(
                User.builder()
                        .username(username)
                        .name(username)
                        .password(passwordEncoder.encode(PASS))
                        .role(role)
                        .distributorId(distributorId)
                        .branchId(branchId)
                        .nationalId(nationalId)
                        .enabled(true)
                        .build()));
    }

    private String minimalAnnualInspectionBody(Long inspectorUserId) {
        return "{"
                + "\"printerId\":" + printerId + ","
                + "\"userId\":" + inspectorUserId + ","
                + "\"sealTampered\":false,"
                + "\"chkPrecinto\":true,"
                + "\"chkEtiquetaFiscal\":true,"
                + "\"chkFactura\":true,"
                + "\"chkNotaCredito\":true,"
                + "\"chkSensorPapel\":true,"
                + "\"notes\":null,"
                + "\"inspectionDate\":\"" + LocalDate.now() + "\""
                + "}";
    }

    private String minimalTechnicalServiceBodyWithoutServiceCenter(Long signerUserId) {
        OffsetDateTime now = OffsetDateTime.now();
        return "{"
                + "\"printerId\":" + printerId + ","
                + "\"userId\":" + signerUserId + ","
                + "\"sealTampered\":false,"
                + "\"notes\":null,"
                + "\"startAt\":\"" + now + "\","
                + "\"endAt\":\"" + now.plusHours(1) + "\","
                + "\"initialZReport\":1,"
                + "\"finalZReport\":2,"
                + "\"cost\":" + BigDecimal.ZERO + ","
                + "\"reportedFailure\":\"falla de prueba\","
                + "\"requestDate\":\"" + LocalDate.now() + "\","
                + "\"initialZDate\":\"" + now + "\","
                + "\"finalZDate\":\"" + now.plusHours(1) + "\""
                + "}";
    }

    private String minimalTechnicalServiceBody(Long signerUserId) {
        OffsetDateTime now = OffsetDateTime.now();
        return "{"
                + "\"printerId\":" + printerId + ","
                + "\"userId\":" + signerUserId + ","
                + "\"serviceCenterId\":" + serviceCenterId + ","
                + "\"sealTampered\":false,"
                + "\"notes\":null,"
                + "\"startAt\":\"" + now + "\","
                + "\"endAt\":\"" + now.plusHours(1) + "\","
                + "\"initialZReport\":1,"
                + "\"finalZReport\":2,"
                + "\"cost\":" + BigDecimal.ZERO + ","
                + "\"reportedFailure\":\"falla de prueba\","
                + "\"requestDate\":\"" + LocalDate.now() + "\","
                + "\"initialZDate\":\"" + now + "\","
                + "\"finalZDate\":\"" + now.plusHours(1) + "\""
                + "}";
    }

    private String tokenFor(String username) throws Exception {
        var response = login(username, PASS, "FISCAL_BOOK");
        assertThat(response.statusCode()).isEqualTo(200);
        Matcher matcher = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(response.body());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private java.net.http.HttpResponse<String> login(String username, String password, String portal)
            throws Exception {
        String body = "{"
                + "\"username\":\"" + username + "\","
                + "\"password\":\"" + password + "\","
                + "\"portal\":\"" + portal + "\""
                + "}";
        return post("/api/auth/login", body, null);
    }

    private java.net.http.HttpResponse<String> post(String path, String body, String token) throws Exception {
        var builder = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return java.net.http.HttpClient.newHttpClient().send(
                builder.build(),
                java.net.http.HttpResponse.BodyHandlers.ofString());
    }

    private java.net.http.HttpResponse<String> get(String path, String token) throws Exception {
        var builder = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI.create("http://localhost:" + port + path))
                .GET();
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return java.net.http.HttpClient.newHttpClient().send(
                builder.build(),
                java.net.http.HttpResponse.BodyHandlers.ofString());
    }

    private java.net.http.HttpResponse<String> put(String path, String body, String token) throws Exception {
        var builder = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .PUT(java.net.http.HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return java.net.http.HttpClient.newHttpClient().send(
                builder.build(),
                java.net.http.HttpResponse.BodyHandlers.ofString());
    }

    private java.net.http.HttpResponse<String> delete(String path, String token) throws Exception {
        var builder = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI.create("http://localhost:" + port + path))
                .DELETE();
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return java.net.http.HttpClient.newHttpClient().send(
                builder.build(),
                java.net.http.HttpResponse.BodyHandlers.ofString());
    }

    private java.net.http.HttpResponse<String> patch(String path, String body, String token) throws Exception {
        var builder = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .method("PATCH", java.net.http.HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return java.net.http.HttpClient.newHttpClient().send(
                builder.build(),
                java.net.http.HttpResponse.BodyHandlers.ofString());
    }
}
