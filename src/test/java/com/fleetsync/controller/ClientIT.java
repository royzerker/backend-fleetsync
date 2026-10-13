package com.fleetsync.controller;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.transaction.support.TransactionTemplate;

import com.fleetsync.entity.Contract;
import com.fleetsync.entity.Invoice;
import com.fleetsync.entity.Payment;
import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.entity.enums.InvoiceStatus;
import com.fleetsync.entity.enums.PaymentMethod;
import com.fleetsync.exception.BusinessRuleException;
import com.fleetsync.repository.ClientRepository;
import com.fleetsync.repository.ContractRepository;
import com.fleetsync.repository.InvoiceRepository;
import com.fleetsync.repository.PaymentRepository;
import com.fleetsync.repository.UserAccountRepository;
import com.fleetsync.repository.VehicleRepository;
import com.fleetsync.service.ClientEligibilityService;
import com.fleetsync.support.AbstractWebIntegrationTest;
import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Assertions;

/** PRD-02 §11 (casos 1–6) + unicidad, edición, estados, ficha y elegibilidad. */
class ClientIT extends AbstractWebIntegrationTest {

    private static final AtomicInteger INVOICE_SEQUENCE = new AtomicInteger(ThreadLocalRandom.current().nextInt(1, 900_000));

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private ContractRepository contractRepository;

    @Autowired
    private InvoiceRepository invoiceRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private UserAccountRepository userRepository;

    @Autowired
    private ClientEligibilityService eligibilityService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    // ------------------------------------------------------------------ morosidad (casos 1 y 2)

    @Test
    void delinquency_overdueInvoiceWithBalance_isMorosoUntilPaid() throws Exception {
        Session operator = login(OPERADOR);
        String clientId = createClient(operator);
        UUID contractId = createContract(clientId, ContractStatus.COMPLETADO);
        UUID invoiceId = createInvoice(contractId, "1000.00", LocalDate.now().minusDays(10), InvoiceStatus.VENCIDA);
        addPayment(invoiceId, "400.00");

        mockMvc.perform(withToken(get("/api/v1/clients/{id}", clientId), operator))
                .andExpect(jsonPath("$.delinquency.paymentStatus").value("MOROSO"))
                .andExpect(jsonPath("$.delinquency.overdueAmount").value(600.00))
                .andExpect(jsonPath("$.delinquency.maxDaysOverdue").value(10));
        mockMvc.perform(withToken(get("/api/v1/clients").param("paymentStatus", "MOROSO"), operator))
                .andExpect(jsonPath("$.content[*].id", hasItem(clientId)));

        addPayment(invoiceId, "600.00");

        mockMvc.perform(withToken(get("/api/v1/clients/{id}", clientId), operator))
                .andExpect(jsonPath("$.delinquency.paymentStatus").value("AL_DIA"))
                .andExpect(jsonPath("$.delinquency.totalBalanceDue").value(0));
        mockMvc.perform(withToken(get("/api/v1/clients").param("paymentStatus", "MOROSO"), operator))
                .andExpect(jsonPath("$.content[*].id", not(hasItem(clientId))));
    }

    @Test
    void delinquency_overdueInvoiceAnulada_doesNotCount() throws Exception {
        Session operator = login(OPERADOR);
        String clientId = createClient(operator);
        UUID contractId = createContract(clientId, ContractStatus.CANCELADO);
        createInvoice(contractId, "800.00", LocalDate.now().minusDays(30), InvoiceStatus.ANULADA);

        mockMvc.perform(withToken(get("/api/v1/clients/{id}", clientId), operator))
                .andExpect(jsonPath("$.delinquency.paymentStatus").value("AL_DIA"))
                .andExpect(jsonPath("$.delinquency.overdueAmount").value(0));
    }

    @Test
    void list_seedDelinquentClient_isMorosoAndSortableByOverdue() throws Exception {
        Session finance = login(FINANZAS);
        mockMvc.perform(withToken(get("/api/v1/clients").param("q", "40098712"), finance))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].fullName").value("Jorge Salas"))
                .andExpect(jsonPath("$.content[0].paymentStatus").value("MOROSO"))
                .andExpect(jsonPath("$.content[0].overdueAmount").value(3580.00));
        mockMvc.perform(withToken(get("/api/v1/clients").param("sort", "overdueAmount,desc"), finance))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].paymentStatus").value("MOROSO"));
    }

    @Test
    void invoicesAndContracts_ofClient_includeBalance() throws Exception {
        Session admin = login(ADMIN);
        String jorge = clientRepository.findAll().stream()
                .filter(c -> c.getDocumentNumber().equals("40098712")).findFirst().orElseThrow().getId().toString();

        mockMvc.perform(withToken(get("/api/v1/clients/{id}/invoices", jorge), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.invoiceNumber == 'B001-00000870')].balanceDue", hasItem(3580.00)));
        mockMvc.perform(withToken(get("/api/v1/clients/{id}/contracts", jorge), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].contractNumber", hasItem("CTR-2026-001038")));
    }

    // ------------------------------------------------------------------ alta (caso 3) y unicidad

    @Test
    void create_dniWithSevenDigits_returns400() throws Exception {
        mockMvc.perform(withToken(post("/api/v1/clients"), login(OPERADOR)).contentType(MediaType.APPLICATION_JSON)
                        .content(json("documentType", "DNI", "documentNumber", "1234567", "fullName", "Juan Pérez",
                                "email", "juan@test.com")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_ruc_isEmpresaWithoutAccount_andDuplicatesReturn409() throws Exception {
        Session operator = login(OPERADOR);
        String ruc = "20" + ThreadLocalRandom.current().nextInt(100_000_000, 999_999_999);
        String email = "empresa" + System.nanoTime() + "@test.com";
        mockMvc.perform(withToken(post("/api/v1/clients"), operator).contentType(MediaType.APPLICATION_JSON)
                        .content(json("documentType", "RUC", "documentNumber", ruc, "fullName", "Transportes SAC",
                                "email", email.toUpperCase())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clientType").value("EMPRESA"))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.hasAccount").value(false))
                .andExpect(jsonPath("$.delinquency.paymentStatus").value("AL_DIA"));

        mockMvc.perform(withToken(post("/api/v1/clients"), operator).contentType(MediaType.APPLICATION_JSON)
                        .content(json("documentType", "RUC", "documentNumber", ruc, "fullName", "Otra SAC",
                                "email", "otra" + System.nanoTime() + "@test.com")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DOCUMENT_ALREADY_EXISTS"));
        mockMvc.perform(withToken(post("/api/v1/clients"), operator).contentType(MediaType.APPLICATION_JSON)
                        .content(json("documentType", "DNI", "documentNumber", newDni(), "fullName", "Otra persona",
                                "email", email)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_EXISTS"));
    }

    // ------------------------------------------------------------------ edición

    @Test
    void update_documentChange_onlyAdministrator() throws Exception {
        Session operator = login(OPERADOR);
        String clientId = createClient(operator);
        String body = json("documentType", "DNI", "documentNumber", newDni(), "fullName", "Nombre Editado",
                "email", "editado" + System.nanoTime() + "@test.com", "phone", "+51987654321");

        mockMvc.perform(withToken(put("/api/v1/clients/{id}", clientId), operator)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("DOCUMENT_CHANGE_NOT_ALLOWED"));
        mockMvc.perform(withToken(put("/api/v1/clients/{id}", clientId), login(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Nombre Editado"))
                .andExpect(jsonPath("$.phone").value("+51987654321"));
    }

    // ------------------------------------------------------------------ estados (caso 4)

    @Test
    void changeStatus_inactivateWithActiveContract_returns422() throws Exception {
        Session operator = login(OPERADOR);
        String clientId = createClient(operator);
        createContract(clientId, ContractStatus.ACTIVO);

        mockMvc.perform(withToken(patch("/api/v1/clients/{id}/status", clientId), operator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("status", "INACTIVO", "reason", "Cierre de cuenta")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CLIENT_HAS_OPEN_CONTRACTS"));
    }

    @Test
    void changeStatus_blockAndInactivate_recordsReasonAndHidesInactive() throws Exception {
        Session operator = login(OPERADOR);
        String clientId = createClient(operator);

        mockMvc.perform(withToken(patch("/api/v1/clients/{id}/status", clientId), operator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("status", "BLOQUEADO", "reason", "Daños sin pagar")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("BLOQUEADO"))
                .andExpect(jsonPath("$.notes").value(org.hamcrest.Matchers.containsString("BLOQUEADO: Daños sin pagar")));
        mockMvc.perform(withToken(patch("/api/v1/clients/{id}/status", clientId), operator)
                        .contentType(MediaType.APPLICATION_JSON).content(json("status", "BLOQUEADO", "reason", "Otra vez")))
                .andExpect(status().isUnprocessableContent());
        mockMvc.perform(withToken(patch("/api/v1/clients/{id}/status", clientId), operator)
                        .contentType(MediaType.APPLICATION_JSON).content(json("status", "INACTIVO", "reason", "Baja")))
                .andExpect(status().isOk());

        mockMvc.perform(withToken(get("/api/v1/clients").param("size", "100"), operator))
                .andExpect(jsonPath("$.content[*].id", not(hasItem(clientId))));
        mockMvc.perform(withToken(get("/api/v1/clients").param("status", "INACTIVO").param("size", "100"), operator))
                .andExpect(jsonPath("$.content[*].id", hasItem(clientId)))
                .andExpect(jsonPath("$.content[*].status", everyItem(org.hamcrest.Matchers.is("INACTIVO"))));
    }

    @Test
    void changeStatus_withoutReason_returns400() throws Exception {
        Session operator = login(OPERADOR);
        String clientId = createClient(operator);
        mockMvc.perform(withToken(patch("/api/v1/clients/{id}/status", clientId), operator)
                        .contentType(MediaType.APPLICATION_JSON).content(json("status", "BLOQUEADO", "reason", " ")))
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------ permisos (casos 5 y 6)

    @Test
    void permissions_clienteCannotList_finanzasCannotCreate() throws Exception {
        mockMvc.perform(withToken(get("/api/v1/clients"), login(CLIENTE)))
                .andExpect(status().isForbidden());
        mockMvc.perform(withToken(post("/api/v1/clients"), login(FINANZAS)).contentType(MediaType.APPLICATION_JSON)
                        .content(json("documentType", "DNI", "documentNumber", newDni(), "fullName", "X",
                                "email", "x" + System.nanoTime() + "@test.com")))
                .andExpect(status().isForbidden());
        mockMvc.perform(withToken(get("/api/v1/me/client-profile"), login(OPERADOR)))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------ mi perfil (HU-02-06)

    @Test
    void myProfile_completeLicense_updatesProfileCompleteFlag() throws Exception {
        Session client = registerClient();
        mockMvc.perform(withToken(get("/api/v1/me/client-profile"), client))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(client.email()))
                .andExpect(jsonPath("$.profileComplete").value(false));

        mockMvc.perform(withToken(put("/api/v1/me/client-profile"), client).contentType(MediaType.APPLICATION_JSON)
                        .content(json("phone", "987654321", "address", "Av. Arequipa 123",
                                "driverLicenseNumber", "q12345678", "driverLicenseExpiry", LocalDate.now().plusYears(2).toString())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.driverLicenseNumber").value("Q12345678"))
                .andExpect(jsonPath("$.profileComplete").value(true));
        mockMvc.perform(withToken(get("/api/v1/auth/me"), client))
                .andExpect(jsonPath("$.profileComplete").value(true));
    }

    @Test
    void myProfile_seedClient_returnsOwnData() throws Exception {
        mockMvc.perform(withToken(get("/api/v1/me/client-profile"), login(CLIENTE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentNumber").value("45678912"));
    }

    // ------------------------------------------------------------------ elegibilidad (RN-02-04)

    @Test
    void eligibility_blockedDelinquentOrWithoutLicense_isRejected() throws Exception {
        Session operator = login(OPERADOR);
        LocalDate end = LocalDate.now().plusDays(10);

        String withoutLicense = createClient(operator);
        assertCode(ClientEligibilityService.CLIENT_PROFILE_INCOMPLETE, withoutLicense, end);

        String eligible = createClient(operator, LocalDate.now().plusDays(30));
        eligibilityService.requireEligible(UUID.fromString(eligible), end);
        assertCode(ClientEligibilityService.CLIENT_PROFILE_INCOMPLETE, eligible, LocalDate.now().plusDays(31));

        UUID contractId = createContract(eligible, ContractStatus.COMPLETADO);
        createInvoice(contractId, "100.00", LocalDate.now().minusDays(1), InvoiceStatus.VENCIDA);
        assertCode(ClientEligibilityService.CLIENT_DELINQUENT, eligible, end);

        mockMvc.perform(withToken(patch("/api/v1/clients/{id}/status", eligible), operator)
                        .contentType(MediaType.APPLICATION_JSON).content(json("status", "BLOQUEADO", "reason", "Prueba")))
                .andExpect(status().isOk());
        assertCode(ClientEligibilityService.CLIENT_BLOCKED, eligible, end);
    }

    // ------------------------------------------------------------------ auxiliares

    private void assertCode(String code, String clientId, LocalDate end) {
        BusinessRuleException error = Assertions.assertThrows(BusinessRuleException.class,
                () -> eligibilityService.requireEligible(UUID.fromString(clientId), end));
        Assertions.assertEquals(code, error.getCode());
    }

    private String createClient(Session session) throws Exception {
        return createClient(session, null);
    }

    private String createClient(Session session, LocalDate licenseExpiry) throws Exception {
        String body = mockMvc.perform(withToken(post("/api/v1/clients"), session).contentType(MediaType.APPLICATION_JSON)
                        .content(json("documentType", "DNI", "documentNumber", newDni(), "fullName", "Cliente IT",
                                "email", "cliente-it" + System.nanoTime() + "@test.com",
                                "driverLicenseNumber", licenseExpiry != null ? "Q99887766" : null,
                                "driverLicenseExpiry", licenseExpiry != null ? licenseExpiry.toString() : null)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private UUID createContract(String clientId, ContractStatus status) {
        return transactionTemplate.execute(tx -> {
            var vehicle = vehicleRepository.findByPlate("LMN-456").orElseThrow();
            Contract contract = new Contract();
            contract.setContractNumber("TST-" + ThreadLocalRandom.current().nextInt(100000, 999999));
            contract.setClient(clientRepository.findById(UUID.fromString(clientId)).orElseThrow());
            contract.setVehicle(vehicle);
            contract.setCreatedBy(userRepository.findByEmailIgnoreCase(OPERADOR).orElseThrow());
            contract.setStartDate(LocalDate.now().minusDays(40));
            contract.setEndDate(LocalDate.now().minusDays(31));
            contract.setDailyRate(vehicle.getDailyRate());
            contract.setTotalAmount(vehicle.getDailyRate().multiply(BigDecimal.TEN));
            contract.setStatus(status);
            return contractRepository.save(contract).getId();
        });
    }

    private UUID createInvoice(UUID contractId, String total, LocalDate dueDate, InvoiceStatus status) {
        return transactionTemplate.execute(tx -> {
            Invoice invoice = new Invoice();
            invoice.setContract(contractRepository.getReferenceById(contractId));
            invoice.setSeries("T001");
            invoice.setSequenceNumber(INVOICE_SEQUENCE.incrementAndGet());
            invoice.setIssueDate(dueDate.minusDays(15));
            invoice.setDueDate(dueDate);
            BigDecimal amount = new BigDecimal(total);
            BigDecimal subtotal = amount.divide(new BigDecimal("1.18"), 2, java.math.RoundingMode.HALF_UP);
            invoice.setSubtotal(subtotal);
            invoice.setTaxAmount(amount.subtract(subtotal));
            invoice.setTotalAmount(amount);
            invoice.setStatus(status);
            return invoiceRepository.save(invoice).getId();
        });
    }

    private void addPayment(UUID invoiceId, String amount) {
        transactionTemplate.executeWithoutResult(tx -> {
            Payment payment = new Payment();
            payment.setInvoice(invoiceRepository.getReferenceById(invoiceId));
            payment.setAmount(new BigDecimal(amount));
            payment.setPaymentDate(LocalDate.now());
            payment.setPaymentMethod(PaymentMethod.EFECTIVO);
            payment.setReceiptNumber("TST-" + System.nanoTime());
            payment.setRegisteredBy(userRepository.findByEmailIgnoreCase(FINANZAS).orElseThrow());
            paymentRepository.save(payment);
        });
    }

    private static String newDni() {
        return String.valueOf(ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999));
    }
}
