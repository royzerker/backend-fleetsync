package com.fleetsync.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.transaction.support.TransactionTemplate;

import com.fleetsync.entity.Contract;
import com.fleetsync.entity.Vehicle;
import com.fleetsync.entity.VehicleInspection;
import com.fleetsync.entity.enums.AlertType;
import com.fleetsync.entity.enums.BillingFrequency;
import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.entity.enums.InspectionType;
import com.fleetsync.entity.enums.VehicleStatus;
import com.fleetsync.repository.AlertRepository;
import com.fleetsync.repository.ClientRepository;
import com.fleetsync.repository.ContractRepository;
import com.fleetsync.repository.InvoiceRepository;
import com.fleetsync.repository.UserAccountRepository;
import com.fleetsync.repository.VehicleInspectionRepository;
import com.fleetsync.repository.VehicleRepository;
import com.fleetsync.support.AbstractWebIntegrationTest;
import com.jayway.jsonpath.JsonPath;

/** PRD-06 §12 (casos 1–9) y PRD-08 §12 (casos 2–5, 7–9) + recorrido completo de la etapa 8. */
class ContractBillingIT extends AbstractWebIntegrationTest {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private ContractRepository contractRepository;

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private UserAccountRepository userRepository;

    @Autowired
    private VehicleInspectionRepository inspectionRepository;

    @Autowired
    private InvoiceRepository invoiceRepository;

    @Autowired
    private AlertRepository alertRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    // ------------------------------------------------------------------ recorrido completo

    @Test
    void fullFlow_requestApproveDeliverPayReturnWithExtraKm() throws Exception {
        Session client = eligibleClient();
        Session operator = login(OPERADOR);
        Session finance = login(FINANZAS);
        Vehicle vehicle = newVehicle("60.00");
        LocalDate today = today();

        // Solicitud del cliente (HU-06-01): PENDIENTE en revisión, total = días × tarifa.
        String contractId = JsonPath.read(mockMvc.perform(withToken(post("/api/v1/contracts/requests"), client)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("vehicleId", vehicle.getId(), "startDate", today.toString(),
                                "endDate", today.plusDays(4).toString(), "notes", "Viaje a Paracas")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDIENTE"))
                .andExpect(jsonPath("$.approved").value(false))
                .andExpect(jsonPath("$.days").value(5))
                .andExpect(jsonPath("$.totalAmount").value(300.00))
                .andExpect(jsonPath("$.contractNumber").value(org.hamcrest.Matchers.startsWith("CTR-" + today.getYear() + "-")))
                .andReturn().getResponse().getContentAsString(), "$.id");

        // El vehículo deja de verse en el catálogo mientras la solicitud está pendiente (RN-03-07).
        mockMvc.perform(withToken(get("/api/v1/rental-catalog/vehicles/{id}", vehicle.getId()), client))
                .andExpect(status().isNotFound());

        // Entregar sin aprobar → 422.
        mockMvc.perform(withToken(post("/api/v1/contracts/{id}/deliver", contractId), operator)
                        .contentType(MediaType.APPLICATION_JSON).content(delivery(vehicle.getMileageKm())))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CONTRACT_NOT_APPROVED"));

        // Aprobación con condiciones (HU-06-03).
        mockMvc.perform(withToken(post("/api/v1/contracts/{id}/approve", contractId), operator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("depositAmount", 200, "mileageLimitKm", 100, "extraKmRate", 0.50)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approved").value(true))
                .andExpect(jsonPath("$.approvedByName").isNotEmpty())
                .andExpect(jsonPath("$.mileageLimitKm").value(100));

        // Entrega (caso 3): ACTIVO, vehículo ALQUILADO y factura inicial.
        mockMvc.perform(withToken(post("/api/v1/contracts/{id}/deliver", contractId), operator)
                        .contentType(MediaType.APPLICATION_JSON).content(delivery(vehicle.getMileageKm())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVO"))
                .andExpect(jsonPath("$.inspections[0].inspectionType").value("ENTREGA"))
                .andExpect(jsonPath("$.balanceDue").value(300.00));
        assertThat(vehicleRepository.findById(vehicle.getId()).orElseThrow().getStatus()).isEqualTo(VehicleStatus.ALQUILADO);

        String invoices = mockMvc.perform(withToken(get("/api/v1/contracts/{id}/invoices", contractId), finance))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].totalAmount").value(300.00))
                .andExpect(jsonPath("$[0].status").value("PENDIENTE"))
                .andExpect(jsonPath("$[0].invoiceNumber").value(org.hamcrest.Matchers.startsWith("B001-")))
                .andReturn().getResponse().getContentAsString();
        String invoiceId = JsonPath.read(invoices, "$[0].id");

        // El cliente ve su factura; Finanzas registra el pago completo → PAGADA.
        mockMvc.perform(withToken(get("/api/v1/invoices/{id}", invoiceId), client)).andExpect(status().isOk());
        mockMvc.perform(withToken(post("/api/v1/payments"), finance).contentType(MediaType.APPLICATION_JSON)
                        .content(payment(invoiceId, "300.00", "EFECTIVO", null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.receiptNumber").value(org.hamcrest.Matchers.startsWith("REC-")));
        mockMvc.perform(withToken(get("/api/v1/invoices/{id}", invoiceId), finance))
                .andExpect(jsonPath("$.status").value("PAGADA"))
                .andExpect(jsonPath("$.balanceDue").value(0));

        // Devolución con 400 km recorridos (caso 4): 300 km extra × 0.50 = S/ 150.00.
        String returnBody = json("mileageKm", vehicle.getMileageKm() + 400, "fuelLevelPct", 80,
                "damagesFound", false, "fuelCharge", 0, "damageCharge", 0);
        mockMvc.perform(withToken(post("/api/v1/contracts/{id}/return/preview", contractId), operator)
                        .contentType(MediaType.APPLICATION_JSON).content(returnBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kmDriven").value(400))
                .andExpect(jsonPath("$.charges[0].type").value("KILOMETRAJE_EXTRA"))
                .andExpect(jsonPath("$.totalCharges").value(150.00));
        mockMvc.perform(withToken(post("/api/v1/contracts/{id}/return", contractId), operator)
                        .contentType(MediaType.APPLICATION_JSON).content(returnBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETADO"))
                .andExpect(jsonPath("$.balanceDue").value(150.00));

        Vehicle returned = vehicleRepository.findById(vehicle.getId()).orElseThrow();
        assertThat(returned.getStatus()).isEqualTo(VehicleStatus.DISPONIBLE);
        assertThat(returned.getMileageKm()).isEqualTo(vehicle.getMileageKm() + 400);
        mockMvc.perform(withToken(get("/api/v1/contracts/{id}/invoices", contractId), finance))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].totalAmount").value(150.00));

        // PDF del contrato (HU-06-11).
        mockMvc.perform(withToken(get("/api/v1/contracts/{id}/pdf", contractId), client))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", MediaType.APPLICATION_PDF_VALUE))
                .andExpect(content().string(org.hamcrest.Matchers.startsWith("%PDF")));
    }

    // ------------------------------------------------------------------ PRD-06 §12

    @Test
    void request_concurrentForSameVehicle_onlyOneSucceeds() throws Exception {
        Vehicle vehicle = newVehicle("80.00");
        List<Session> clients = List.of(eligibleClient(), eligibleClient());
        String body = json("vehicleId", vehicle.getId(), "startDate", today().plusDays(1).toString(),
                "endDate", today().plusDays(3).toString());
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        List<Future<Integer>> results = new ArrayList<>();
        for (Session client : clients) {
            Callable<Integer> call = () -> {
                start.await();
                return mockMvc.perform(withToken(post("/api/v1/contracts/requests"), client)
                        .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse().getStatus();
            };
            results.add(executor.submit(call));
        }
        start.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> result : results) {
            statuses.add(result.get());
        }
        executor.shutdown();

        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
    }

    @Test
    void create_forDelinquentClient_returns422() throws Exception {
        UUID jorge = clientRepository.findAll().stream().filter(c -> c.getDocumentNumber().equals("40098712"))
                .findFirst().orElseThrow().getId();
        Vehicle vehicle = newVehicle("80.00");
        mockMvc.perform(withToken(post("/api/v1/contracts"), login(OPERADOR)).contentType(MediaType.APPLICATION_JSON)
                        .content(json("clientId", jorge, "vehicleId", vehicle.getId(), "startDate", today().toString(),
                                "endDate", today().plusDays(2).toString())))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("CLIENT_DELINQUENT"));
    }

    @Test
    void return_twoDaysLateAt60_chargesPenalty120() throws Exception {
        Vehicle vehicle = newVehicle("60.00");
        UUID contractId = activeContract(vehicle, today().minusDays(6), today().minusDays(2), ContractStatus.VENCIDO,
                BillingFrequency.UNICA);

        mockMvc.perform(withToken(post("/api/v1/contracts/{id}/return", contractId), login(OPERADOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("mileageKm", vehicle.getMileageKm() + 50, "fuelLevelPct", 50, "damagesFound", true,
                                "damagesDescription", "Rayón en puerta", "damageCharge", 236.00, "sendToMaintenance", true)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETADO"));

        mockMvc.perform(withToken(get("/api/v1/contracts/{id}/invoices", contractId), login(FINANZAS)))
                .andExpect(jsonPath("$[0].totalAmount").value(356.00));
        String invoiceId = invoiceRepository.findBalancesByContractIds(List.of(contractId)).getFirst().invoiceId().toString();
        mockMvc.perform(withToken(get("/api/v1/invoices/{id}", invoiceId), login(FINANZAS)))
                .andExpect(jsonPath("$.items[?(@.itemType == 'PENALIDAD')].quantity", hasItem(2.0)))
                .andExpect(jsonPath("$.items[?(@.itemType == 'DANIO')]").isNotEmpty());
        assertThat(vehicleRepository.findById(vehicle.getId()).orElseThrow().getStatus())
                .isEqualTo(VehicleStatus.MANTENIMIENTO);
    }

    @Test
    void lifecycleJob_expiresActiveAndPendingContracts_withoutDuplicatingAlerts() throws Exception {
        UUID active = activeContract(newVehicle("70.00"), today().minusDays(5), today().minusDays(1),
                ContractStatus.ACTIVO, BillingFrequency.UNICA);
        UUID pending = transactionTemplate.execute(tx -> {
            Contract contract = baseContract(newVehicleInTx("70.00"), today().minusDays(1), today().plusDays(3));
            contract.setStatus(ContractStatus.PENDIENTE);
            return contractRepository.save(contract).getId();
        });
        Session admin = login(ADMIN);

        mockMvc.perform(withToken(post("/api/v1/admin/jobs/contract-lifecycle/run"), admin)).andExpect(status().isOk());
        mockMvc.perform(withToken(post("/api/v1/admin/jobs/contract-lifecycle/run"), admin)).andExpect(status().isOk());

        assertThat(contractRepository.findById(active).orElseThrow().getStatus()).isEqualTo(ContractStatus.VENCIDO);
        Contract expired = contractRepository.findById(pending).orElseThrow();
        assertThat(expired.getStatus()).isEqualTo(ContractStatus.CANCELADO);
        assertThat(expired.getCancellationReason()).isEqualTo("Solicitud expirada sin entrega");
        assertThat(countAlerts(AlertType.CONTRATO_VENCIDO, active)).isEqualTo(1);
        assertThat(countAlerts(AlertType.SOLICITUD_EXPIRADA, pending)).isEqualTo(1);
    }

    @Test
    void client_cannotSeeOtherClientsContractsOrInvoices() throws Exception {
        Session stranger = eligibleClient();
        UUID carlosContract = contractRepository.findByContractNumber("CTR-2026-001042").orElseThrow().getId();
        UUID carlosInvoice = invoiceRepository.findBySeriesAndSequenceNumber("B001", 889).orElseThrow().getId();

        mockMvc.perform(withToken(get("/api/v1/contracts/{id}", carlosContract), stranger)).andExpect(status().isNotFound());
        mockMvc.perform(withToken(get("/api/v1/invoices/{id}", carlosInvoice), stranger)).andExpect(status().isNotFound());
        mockMvc.perform(withToken(get("/api/v1/contracts"), stranger))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(withToken(get("/api/v1/contracts/{id}", carlosContract), login(CLIENTE))).andExpect(status().isOk());
    }

    @Test
    void cancelActive_withoutReturnInspection_returns400() throws Exception {
        UUID contractId = activeContract(newVehicle("70.00"), today().minusDays(1), today().plusDays(5),
                ContractStatus.ACTIVO, BillingFrequency.UNICA);
        mockMvc.perform(withToken(post("/api/v1/contracts/{id}/cancel", contractId), login(OPERADOR))
                        .contentType(MediaType.APPLICATION_JSON).content(json("reason", "Cliente se retira")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RETURN_INSPECTION_REQUIRED"));
    }

    @Test
    void quote_seedLikeContract_59DaysAt60() throws Exception {
        Vehicle vehicle = newVehicle("60.00");
        LocalDate start = today().plusDays(1);
        mockMvc.perform(withToken(post("/api/v1/contracts/quote"), login(CLIENTE)).contentType(MediaType.APPLICATION_JSON)
                        .content(json("vehicleId", vehicle.getId(), "startDate", start.toString(),
                                "endDate", start.plusDays(58).toString())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days").value(59))
                .andExpect(jsonPath("$.totalAmount").value(3540.00))
                .andExpect(jsonPath("$.billingFrequency").value("MENSUAL"));
    }

    // ------------------------------------------------------------------ PRD-08 §12

    @Test
    void payments_onSeedInvoice889_exceedPayAndVoid() throws Exception {
        Session finance = login(FINANZAS);
        String invoiceId = invoiceRepository.findBySeriesAndSequenceNumber("B001", 889).orElseThrow().getId().toString();

        mockMvc.perform(withToken(get("/api/v1/invoices/{id}", invoiceId), finance))
                .andExpect(jsonPath("$.status").value("PARCIAL"))
                .andExpect(jsonPath("$.balanceDue").value(450.00))
                .andExpect(jsonPath("$.subtotal").value(1423.73))
                .andExpect(jsonPath("$.taxAmount").value(256.27));
        mockMvc.perform(withToken(post("/api/v1/payments"), finance).contentType(MediaType.APPLICATION_JSON)
                        .content(payment(invoiceId, "500.00", "EFECTIVO", null)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("PAYMENT_EXCEEDS_BALANCE"));
        mockMvc.perform(withToken(post("/api/v1/payments"), finance).contentType(MediaType.APPLICATION_JSON)
                        .content(payment(invoiceId, "450.00", "YAPE", null)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("OPERATION_REFERENCE_REQUIRED"));

        String paymentId = JsonPath.read(mockMvc.perform(withToken(post("/api/v1/payments"), finance)
                        .contentType(MediaType.APPLICATION_JSON).content(payment(invoiceId, "450.00", "YAPE", "OP-123")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
        mockMvc.perform(withToken(get("/api/v1/invoices/{id}", invoiceId), finance))
                .andExpect(jsonPath("$.status").value("PAGADA"));

        // Anular factura con pagos → 422 (caso 7).
        mockMvc.perform(withToken(post("/api/v1/invoices/{id}/void", invoiceId), finance)
                        .contentType(MediaType.APPLICATION_JSON).content(json("reason", "Error")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVOICE_HAS_PAYMENTS"));

        // Anular el pago de 450 → vuelve a PARCIAL (caso 4).
        mockMvc.perform(withToken(post("/api/v1/payments/{id}/void", paymentId), finance)
                        .contentType(MediaType.APPLICATION_JSON).content(json("reason", "Pago duplicado")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ANULADO"));
        mockMvc.perform(withToken(get("/api/v1/invoices/{id}", invoiceId), finance))
                .andExpect(jsonPath("$.status").value("PARCIAL"))
                .andExpect(jsonPath("$.balanceDue").value(450.00));
    }

    @Test
    void companyClient_getsFacturaF001() throws Exception {
        Session operator = login(OPERADOR);
        String ruc = "20" + ThreadLocalRandom.current().nextInt(100_000_000, 999_999_999);
        String clientId = JsonPath.read(mockMvc.perform(withToken(post("/api/v1/clients"), operator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("documentType", "RUC", "documentNumber", ruc, "fullName", "Logística SAC",
                                "email", "empresa" + System.nanoTime() + "@test.com", "driverLicenseNumber", "Q1234567",
                                "driverLicenseExpiry", today().plusYears(1).toString())))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        Vehicle vehicle = newVehicle("100.00");
        String contractId = JsonPath.read(mockMvc.perform(withToken(post("/api/v1/contracts"), operator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("clientId", clientId, "vehicleId", vehicle.getId(), "startDate", today().toString(),
                                "endDate", today().plusDays(1).toString())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.approved").value(true))
                .andReturn().getResponse().getContentAsString(), "$.id");

        mockMvc.perform(withToken(post("/api/v1/contracts/{id}/deliver", contractId), operator)
                        .contentType(MediaType.APPLICATION_JSON).content(delivery(vehicle.getMileageKm())))
                .andExpect(status().isOk());
        mockMvc.perform(withToken(get("/api/v1/contracts/{id}/invoices", contractId), login(FINANZAS)))
                .andExpect(jsonPath("$[0].documentType").value("FACTURA"))
                .andExpect(jsonPath("$[0].invoiceNumber").value(org.hamcrest.Matchers.startsWith("F001-")));
    }

    @Test
    void periodicAndOverdueJobs_areIdempotent() throws Exception {
        UUID contractId = activeContract(newVehicle("50.00"), today().minusDays(40), today().plusDays(20),
                ContractStatus.ACTIVO, BillingFrequency.MENSUAL);
        Session admin = login(ADMIN);

        mockMvc.perform(withToken(post("/api/v1/admin/jobs/periodic-invoice/run"), admin)).andExpect(status().isOk());
        mockMvc.perform(withToken(post("/api/v1/admin/jobs/periodic-invoice/run"), admin)).andExpect(status().isOk());
        // Periodo 1 (hace 40 días) y periodo 2 (iniciado hace ~10 días); el tercero aún no empieza.
        assertThat(invoiceRepository.findBalancesByContractIds(List.of(contractId))).hasSize(2);

        // Una factura con vencimiento pasado pasa a VENCIDA con alerta (HU-08-11).
        UUID invoiceId = invoiceRepository.findBalancesByContractIds(List.of(contractId)).getFirst().invoiceId();
        transactionTemplate.executeWithoutResult(tx ->
                invoiceRepository.findById(invoiceId).orElseThrow().setDueDate(today().minusDays(3)));
        mockMvc.perform(withToken(post("/api/v1/admin/jobs/invoice-overdue/run"), admin)).andExpect(status().isOk());
        mockMvc.perform(withToken(post("/api/v1/admin/jobs/invoice-overdue/run"), admin)).andExpect(status().isOk());

        mockMvc.perform(withToken(get("/api/v1/invoices/{id}", invoiceId), admin))
                .andExpect(jsonPath("$.status").value("VENCIDA"))
                .andExpect(jsonPath("$.daysOverdue").value(3));
        Long overdueAlerts = transactionTemplate.execute(tx -> alertRepository.findAll().stream()
                .filter(a -> a.getAlertType() == AlertType.FACTURA_VENCIDA && a.getInvoice() != null
                        && a.getInvoice().getId().equals(invoiceId))
                .count());
        assertThat(overdueAlerts).isEqualTo(1L);
    }

    @Test
    void permissions_financeCannotCreateContracts_operatorCannotRegisterPayments() throws Exception {
        mockMvc.perform(withToken(post("/api/v1/contracts"), login(FINANZAS)).contentType(MediaType.APPLICATION_JSON)
                        .content(json("clientId", UUID.randomUUID(), "vehicleId", UUID.randomUUID(),
                                "startDate", today().toString(), "endDate", today().toString())))
                .andExpect(status().isForbidden());
        mockMvc.perform(withToken(post("/api/v1/payments"), login(OPERADOR)).contentType(MediaType.APPLICATION_JSON)
                        .content(payment(UUID.randomUUID().toString(), "10.00", "EFECTIVO", null)))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------ auxiliares

    private static LocalDate today() {
        return LocalDate.now(LIMA);
    }

    /** Cliente nuevo con licencia vigente (elegible, RN-02-04). */
    private Session eligibleClient() throws Exception {
        Session client = registerClient();
        mockMvc.perform(withToken(put("/api/v1/me/client-profile"), client).contentType(MediaType.APPLICATION_JSON)
                        .content(json("driverLicenseNumber", "Q" + System.nanoTime() % 100_000_000,
                                "driverLicenseExpiry", today().plusYears(2).toString())))
                .andExpect(status().isOk());
        return client;
    }

    private Vehicle newVehicle(String dailyRate) {
        return transactionTemplate.execute(tx -> newVehicleInTx(dailyRate));
    }

    private Vehicle newVehicleInTx(String dailyRate) {
        Vehicle template = vehicleRepository.findByPlate("QRS-321").orElseThrow();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Vehicle vehicle = new Vehicle();
        vehicle.setPlate("C" + (char) ('A' + random.nextInt(26)) + (char) ('A' + random.nextInt(26)) + "-"
                + random.nextInt(100, 1000));
        vehicle.setModel(template.getModel());
        vehicle.setCategory(template.getCategory());
        vehicle.setManufactureYear((short) 2024);
        vehicle.setDailyRate(new BigDecimal(dailyRate));
        vehicle.setMileageKm(10_000);
        vehicle.setStatus(VehicleStatus.DISPONIBLE);
        return vehicleRepository.save(vehicle);
    }

    private Contract baseContract(Vehicle vehicle, LocalDate start, LocalDate end) {
        Contract contract = new Contract();
        contract.setContractNumber("IT-" + System.nanoTime() % 1_000_000_000L);
        contract.setClient(clientRepository.findByDocumentTypeAndDocumentNumber(com.fleetsync.entity.enums.DocumentType.DNI,
                "41235678").orElseThrow());
        contract.setVehicle(vehicle);
        contract.setCreatedBy(userRepository.findByEmailIgnoreCase(OPERADOR).orElseThrow());
        contract.setStartDate(start);
        contract.setEndDate(end);
        contract.setDailyRate(vehicle.getDailyRate());
        contract.setTotalAmount(vehicle.getDailyRate().multiply(
                BigDecimal.valueOf(java.time.temporal.ChronoUnit.DAYS.between(start, end) + 1)));
        return contract;
    }

    /** Contrato ya entregado (con acta de ENTREGA) creado directamente en BD. */
    private UUID activeContract(Vehicle vehicle, LocalDate start, LocalDate end, ContractStatus status,
            BillingFrequency frequency) {
        return transactionTemplate.execute(tx -> {
            Vehicle managed = vehicleRepository.findById(vehicle.getId()).orElseThrow();
            managed.setStatus(VehicleStatus.ALQUILADO);
            Contract contract = baseContract(managed, start, end);
            contract.setStatus(status);
            contract.setBillingFrequency(frequency);
            contract.setApprovedAt(start.atStartOfDay(LIMA).toInstant());
            contract.setApprovedBy(contract.getCreatedBy());
            contractRepository.save(contract);
            VehicleInspection inspection = new VehicleInspection();
            inspection.setContract(contract);
            inspection.setInspectionType(InspectionType.ENTREGA);
            inspection.setMileageKm(managed.getMileageKm());
            inspection.setFuelLevelPct((short) 100);
            inspection.setInspectedBy(contract.getCreatedBy());
            inspection.setInspectedAt(start.atStartOfDay(LIMA).toInstant());
            inspectionRepository.save(inspection);
            return contract.getId();
        });
    }

    private long countAlerts(AlertType type, UUID contractId) {
        Long count = transactionTemplate.execute(tx -> alertRepository.findAll().stream()
                .filter(a -> a.getAlertType() == type && a.getContract() != null
                        && a.getContract().getId().equals(contractId))
                .count());
        return count == null ? 0 : count;
    }

    private String delivery(int mileageKm) {
        return json("mileageKm", mileageKm, "fuelLevelPct", 100, "exteriorCondition", "Sin observaciones",
                "interiorCondition", "Limpio", "damagesFound", false);
    }

    private String payment(String invoiceId, String amount, String method, String reference) {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("invoiceId", invoiceId);
        body.put("amount", new BigDecimal(amount));
        body.put("paymentDate", today().toString());
        body.put("paymentMethod", method);
        body.put("operationReference", reference);
        return jsonMapper.writeValueAsString(body);
    }
}
