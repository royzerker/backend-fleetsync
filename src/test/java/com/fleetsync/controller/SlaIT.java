package com.fleetsync.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import com.fleetsync.entity.Contract;
import com.fleetsync.entity.MaintenanceRecord;
import com.fleetsync.entity.Vehicle;
import com.fleetsync.entity.enums.AlertSeverity;
import com.fleetsync.entity.enums.AlertType;
import com.fleetsync.entity.enums.BillingFrequency;
import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.entity.enums.MaintenanceStatus;
import com.fleetsync.entity.enums.MaintenanceType;
import com.fleetsync.entity.enums.VehicleStatus;
import com.fleetsync.repository.AlertRepository;
import com.fleetsync.repository.ClientRepository;
import com.fleetsync.repository.ContractRepository;
import com.fleetsync.repository.MaintenanceRecordRepository;
import com.fleetsync.repository.SlaComplianceRecordRepository;
import com.fleetsync.repository.SlaMetricRepository;
import com.fleetsync.repository.UserAccountRepository;
import com.fleetsync.repository.VehicleRepository;
import com.fleetsync.service.InvoiceService;
import com.fleetsync.support.AbstractWebIntegrationTest;
import com.jayway.jsonpath.JsonPath;

/** PRD-07 §11 (casos 2–5 de punta a punta), reglas de definición y medición manual. */
class SlaIT extends AbstractWebIntegrationTest {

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
    private SlaMetricRepository metricRepository;

    @Autowired
    private SlaComplianceRecordRepository recordRepository;

    @Autowired
    private MaintenanceRecordRepository maintenanceRepository;

    @Autowired
    private AlertRepository alertRepository;

    @Autowired
    private InvoiceService invoiceService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    void measurementJob_availabilityBreach_alertsOnce_andNextInvoiceGetsDiscount() throws Exception {
        LocalDate monthStart = today().minusMonths(1).withDayOfMonth(1);
        LocalDate monthEnd = monthStart.withDayOfMonth(monthStart.lengthOfMonth());
        Vehicle vehicle = newVehicle();
        Contract contract = newContract(vehicle, registeredClientId(), monthStart, monthStart.plusMonths(3).minusDays(1),
                c -> c.setBillingFrequency(BillingFrequency.MENSUAL));
        // 3 días en mantenimiento dentro del mes anterior.
        history(vehicle, at(monthStart), VehicleStatus.DISPONIBLE, VehicleStatus.ALQUILADO);
        history(vehicle, at(monthStart.plusDays(5)), VehicleStatus.ALQUILADO, VehicleStatus.MANTENIMIENTO);
        history(vehicle, at(monthStart.plusDays(8)), VehicleStatus.MANTENIMIENTO, VehicleStatus.ALQUILADO);
        Session operator = login(OPERADOR);
        Session admin = login(ADMIN);
        String slaId = addSla(operator, contract.getId(), "DISPONIBILIDAD", "95.00", "MENSUAL", "5.00");
        // Facturas ya emitidas de los periodos iniciados (el descuento va en la siguiente).
        mockMvc.perform(withToken(post("/api/v1/admin/jobs/periodic-invoice/run"), admin)).andExpect(status().isOk());

        mockMvc.perform(withToken(post("/api/v1/admin/jobs/sla-measurement/run"), admin)).andExpect(status().isOk());
        mockMvc.perform(withToken(post("/api/v1/admin/jobs/sla-measurement/run"), admin)).andExpect(status().isOk());

        int days = monthStart.lengthOfMonth();
        BigDecimal expected = BigDecimal.valueOf(days - 3L).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(days), 2, RoundingMode.HALF_UP);
        BigDecimal penalty = new BigDecimal("56.00").multiply(BigDecimal.valueOf(days))
                .multiply(new BigDecimal("0.05")).setScale(2, RoundingMode.HALF_UP);
        // Caso 3: una sola medición aunque el job corra dos veces.
        mockMvc.perform(withToken(get("/api/v1/contract-slas/{id}/compliance-records", slaId), operator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].periodStart").value(monthStart.toString()))
                .andExpect(jsonPath("$[0].periodEnd").value(monthEnd.toString()))
                .andExpect(jsonPath("$[0].measuredValue").value(expected.doubleValue()))
                .andExpect(jsonPath("$[0].compliant").value(false))
                .andExpect(jsonPath("$[0].penaltyAmount").value(penalty.doubleValue()))
                .andExpect(jsonPath("$[0].penaltyStatus").value("PENDIENTE"));
        UUID recordId = recordIds(UUID.fromString(slaId)).getFirst();
        // Caso 2: alerta SLA_INCUMPLIDO de severidad ALTA.
        assertThat(alertSeverities(recordId)).containsExactly(AlertSeverity.ALTA);

        // Caso 5: la siguiente factura periódica incluye el DESCUENTO (una sola vez, RN-07-05).
        invoiceService.issueDuePeriodInvoices(contract.getId(), monthStart.plusMonths(2));
        String invoices = mockMvc.perform(withToken(get("/api/v1/invoices").param("contractId", contract.getId().toString())
                        .param("sort", "issueDate,asc").param("sort", "sequenceNumber,asc"), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andReturn().getResponse().getContentAsString();
        String lastInvoice = JsonPath.read(invoices, "$.content[2].id");
        BigDecimal rental = new BigDecimal("56.00").multiply(BigDecimal.valueOf(
                monthStart.plusMonths(3).minusDays(1).toEpochDay() - monthStart.plusMonths(2).toEpochDay() + 1));
        mockMvc.perform(withToken(get("/api/v1/invoices/{id}", lastInvoice), admin))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[?(@.itemType == 'DESCUENTO')].lineTotal").value(
                        org.hamcrest.Matchers.contains(penalty.negate().divide(new BigDecimal("1.18"), 2, RoundingMode.HALF_UP)
                                .doubleValue())))
                .andExpect(jsonPath("$.totalAmount").value(rental.subtract(penalty).doubleValue()));
        mockMvc.perform(withToken(get("/api/v1/contract-slas/{id}/compliance-records", slaId), operator))
                .andExpect(jsonPath("$[0].penaltyStatus").value("APLICADA"))
                .andExpect(jsonPath("$[0].penaltyInvoiceId").value(lastInvoice));

        // Anular la factura libera el descuento para la siguiente.
        mockMvc.perform(withToken(post("/api/v1/invoices/{id}/void", lastInvoice), admin)
                        .contentType(MediaType.APPLICATION_JSON).content(json("reason", "Prueba de anulación")))
                .andExpect(status().isOk());
        mockMvc.perform(withToken(get("/api/v1/contract-slas/{id}/compliance-records", slaId), operator))
                .andExpect(jsonPath("$[0].penaltyStatus").value("PENDIENTE"));

        // Con mediciones ya no se edita el SLA.
        mockMvc.perform(withToken(put("/api/v1/contract-slas/{id}", slaId), operator).contentType(MediaType.APPLICATION_JSON)
                        .content(json("thresholdValue", 90, "measurementPeriod", "MENSUAL", "penaltyPct", 5)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLA_HAS_MEASUREMENTS"));
    }

    @Test
    void manualReplacementTime_30hAgainst24_breaches_andOnlyAdminDeletes() throws Exception {
        Vehicle vehicle = newVehicle();
        Contract contract = newContract(vehicle, registeredClientId(), today().minusDays(10), today().plusDays(10), c -> { });
        Session operator = login(OPERADOR);
        String slaId = addSla(operator, contract.getId(), "TIEMPO_REEMPLAZO", "24.00", "CONTRATO", "0");
        String body = json("periodStart", today().minusDays(10).toString(), "periodEnd", today().minusDays(1).toString(),
                "measuredValue", 30, "notes", "Reemplazo por falla de batería");

        String created = mockMvc.perform(withToken(post("/api/v1/contract-slas/{id}/compliance-records", slaId), operator)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.compliant").value(false))
                .andExpect(jsonPath("$.manual").value(true))
                .andExpect(jsonPath("$.penaltyStatus").value("NO_APLICA"))
                .andReturn().getResponse().getContentAsString();
        UUID recordId = UUID.fromString(JsonPath.read(created, "$.id"));
        assertThat(alertSeverities(recordId)).containsExactly(AlertSeverity.ALTA);

        mockMvc.perform(withToken(post("/api/v1/contract-slas/{id}/compliance-records", slaId), operator)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLA_MEASUREMENT_EXISTS"));
        mockMvc.perform(withToken(post("/api/v1/contract-slas/{id}/compliance-records", slaId), operator)
                        .contentType(MediaType.APPLICATION_JSON).content(json("periodStart", today().toString(),
                                "periodEnd", today().plusDays(1).toString(), "measuredValue", 2)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_PERIOD"));

        mockMvc.perform(withToken(delete("/api/v1/sla/compliance-records/{id}", recordId), operator))
                .andExpect(status().isForbidden());
        mockMvc.perform(withToken(delete("/api/v1/sla/compliance-records/{id}", recordId), login(ADMIN)))
                .andExpect(status().isNoContent());
        assertThat(recordRepository.existsById(recordId)).isFalse();
        assertThat(alertSeverities(recordId)).isEmpty();
    }

    @Test
    void definitionRules_duplicatesThresholdsStatusAndPermissions() throws Exception {
        Vehicle vehicle = newVehicle();
        Session client = registerClient();
        UUID clientId = clientRepository.findByEmailIgnoreCase(client.email()).orElseThrow().getId();
        Contract contract = newContract(vehicle, clientId, today().minusDays(3), today().plusDays(20), c -> { });
        Session operator = login(OPERADOR);
        String slaId = addSla(operator, contract.getId(), "DISPONIBILIDAD", "95.00", "MENSUAL", "5.00");

        createSla(operator, contract.getId(), "DISPONIBILIDAD", "90.00", "SEMANAL", "1")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SLA_METRIC_DUPLICATE"));
        createSla(operator, contract.getId(), "MANTENIMIENTO_A_TIEMPO", "120", "MENSUAL", "0")
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_THRESHOLD"));
        createSla(operator, contract.getId(), "TIEMPO_RESPUESTA", "0", "MENSUAL", "0")
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_THRESHOLD"));
        createSla(login(FINANZAS), contract.getId(), "TIEMPO_RESPUESTA", "4", "MENSUAL", "0")
                .andExpect(status().isForbidden());
        // Una métrica automática no se registra a mano.
        mockMvc.perform(withToken(post("/api/v1/contract-slas/{id}/compliance-records", slaId), operator)
                        .contentType(MediaType.APPLICATION_JSON).content(json("periodStart", today().minusDays(3).toString(),
                                "periodEnd", today().minusDays(1).toString(), "measuredValue", 99)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("SLA_METRIC_AUTOMATIC"));

        // El cliente ve los SLA de su contrato; otro cliente recibe 404.
        mockMvc.perform(withToken(get("/api/v1/contracts/{id}/slas", contract.getId()), client))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].metric.code").value("DISPONIBILIDAD"))
                .andExpect(jsonPath("$[0].metric.operatorSymbol").value(">="));
        mockMvc.perform(withToken(get("/api/v1/contracts/{id}/slas", contract.getId()), login(CLIENTE)))
                .andExpect(status().isNotFound());

        transactionTemplate.executeWithoutResult(tx -> contractRepository.findById(contract.getId()).orElseThrow()
                .setStatus(ContractStatus.COMPLETADO));
        createSla(operator, contract.getId(), "TIEMPO_RESPUESTA", "4", "MENSUAL", "0")
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_CONTRACT_STATUS"));
    }

    @Test
    void measurementJob_closedContract_measuresMaintenanceOnTimeForWholeContract() throws Exception {
        Vehicle vehicle = newVehicle();
        LocalDate start = today().minusDays(20);
        Contract contract = newContract(vehicle, registeredClientId(), start, today().plusDays(5), c -> { });
        Session operator = login(OPERADOR);
        String slaId = addSla(operator, contract.getId(), "MANTENIMIENTO_A_TIEMPO", "90", "CONTRATO", "0");
        maintenance(vehicle, start.plusDays(2), start.plusDays(2));
        maintenance(vehicle, start.plusDays(6), start.plusDays(8));
        transactionTemplate.executeWithoutResult(tx -> {
            Contract c = contractRepository.findById(contract.getId()).orElseThrow();
            c.setStatus(ContractStatus.COMPLETADO);
            c.setActualReturnDate(today().minusDays(1));
        });

        mockMvc.perform(withToken(post("/api/v1/admin/jobs/sla-measurement/run"), login(ADMIN))).andExpect(status().isOk());

        mockMvc.perform(withToken(get("/api/v1/contracts/{id}/slas", contract.getId()), operator))
                .andExpect(jsonPath("$[0].id").value(slaId))
                .andExpect(jsonPath("$[0].measurementCount").value(1))
                .andExpect(jsonPath("$[0].lastMeasurement.periodStart").value(start.toString()))
                .andExpect(jsonPath("$[0].lastMeasurement.periodEnd").value(today().minusDays(1).toString()))
                .andExpect(jsonPath("$[0].lastMeasurement.measuredValue").value(50.0))
                .andExpect(jsonPath("$[0].lastMeasurement.compliant").value(false));
        mockMvc.perform(withToken(get("/api/v1/sla/compliance-records").param("contractId", contract.getId().toString())
                        .param("compliant", "false"), login(FINANZAS)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].vehiclePlate").value(vehicle.getPlate()));
        mockMvc.perform(withToken(get("/api/v1/sla/compliance-summary").param("contractId", contract.getId().toString()),
                        operator))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.complianceRate").value(0.0));
    }

    // ------------------------------------------------------------------ auxiliares

    private static LocalDate today() {
        return LocalDate.now(LIMA);
    }

    private static Instant at(LocalDate date) {
        return date.atStartOfDay(LIMA).toInstant();
    }

    private String addSla(Session session, UUID contractId, String metric, String threshold, String period, String penalty)
            throws Exception {
        String body = createSla(session, contractId, metric, threshold, period, penalty)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.active").value(true))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private org.springframework.test.web.servlet.ResultActions createSla(Session session, UUID contractId, String metric,
            String threshold, String period, String penalty) throws Exception {
        UUID metricId = metricRepository.findByCode(metric).orElseThrow().getId();
        return mockMvc.perform(withToken(post("/api/v1/contracts/{id}/slas", contractId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json("slaMetricId", metricId, "thresholdValue", new BigDecimal(threshold),
                        "measurementPeriod", period, "penaltyPct", new BigDecimal(penalty))));
    }

    private UUID registeredClientId() throws Exception {
        return clientRepository.findByEmailIgnoreCase(registerClient().email()).orElseThrow().getId();
    }

    private Vehicle newVehicle() {
        return transactionTemplate.execute(tx -> {
            Vehicle template = vehicleRepository.findByPlate("QRS-321").orElseThrow();
            ThreadLocalRandom random = ThreadLocalRandom.current();
            Vehicle vehicle = new Vehicle();
            vehicle.setPlate("S" + (char) ('A' + random.nextInt(26)) + (char) ('A' + random.nextInt(26)) + "-"
                    + random.nextInt(100, 1000));
            vehicle.setModel(template.getModel());
            vehicle.setCategory(template.getCategory());
            vehicle.setManufactureYear((short) 2024);
            vehicle.setDailyRate(new BigDecimal("56.00"));
            vehicle.setMileageKm(10_000);
            vehicle.setStatus(VehicleStatus.ALQUILADO);
            return vehicleRepository.save(vehicle);
        });
    }

    private Contract newContract(Vehicle vehicle, UUID clientId, LocalDate start, LocalDate end, Consumer<Contract> customizer) {
        return transactionTemplate.execute(tx -> {
            Contract contract = new Contract();
            contract.setContractNumber("SLA-" + System.nanoTime() % 1_000_000_000L);
            contract.setClient(clientRepository.findById(clientId).orElseThrow());
            contract.setVehicle(vehicleRepository.findById(vehicle.getId()).orElseThrow());
            contract.setCreatedBy(userRepository.findByEmailIgnoreCase(OPERADOR).orElseThrow());
            contract.setStartDate(start);
            contract.setEndDate(end);
            contract.setDailyRate(new BigDecimal("56.00"));
            contract.setTotalAmount(new BigDecimal("56.00").multiply(BigDecimal.valueOf(end.toEpochDay() - start.toEpochDay() + 1)));
            contract.setStatus(ContractStatus.ACTIVO);
            customizer.accept(contract);
            return contractRepository.save(contract);
        });
    }

    /** {@code changed_at} lo fija @CreationTimestamp; para el pasado se inserta directo. */
    private void history(Vehicle vehicle, Instant changedAt, VehicleStatus previous, VehicleStatus next) {
        jdbcTemplate.update("insert into vehicle_status_history (id, vehicle_id, previous_status, new_status, reason, changed_at)"
                + " values (?, ?, ?, ?, ?, ?)", UUID.randomUUID(), vehicle.getId(), previous.name(), next.name(),
                "Prueba SLA", Timestamp.from(changedAt));
    }

    private void maintenance(Vehicle vehicle, LocalDate scheduled, LocalDate started) {
        transactionTemplate.executeWithoutResult(tx -> {
            MaintenanceRecord record = new MaintenanceRecord();
            record.setVehicle(vehicleRepository.findById(vehicle.getId()).orElseThrow());
            record.setMaintenanceType(MaintenanceType.PREVENTIVO);
            record.setStatus(MaintenanceStatus.COMPLETADO);
            record.setScheduledDate(scheduled);
            record.setStartedAt(started.atTime(9, 0).atZone(LIMA).toInstant());
            record.setCompletedAt(started.atTime(17, 0).atZone(LIMA).toInstant());
            maintenanceRepository.save(record);
        });
    }

    private List<UUID> recordIds(UUID slaId) {
        return transactionTemplate.execute(tx -> recordRepository.findByContractSlaIdOrderByPeriodEndDesc(slaId).stream()
                .map(r -> r.getId()).toList());
    }

    private List<AlertSeverity> alertSeverities(UUID recordId) {
        return transactionTemplate.execute(tx -> alertRepository.findAll().stream()
                .filter(a -> a.getAlertType() == AlertType.SLA_INCUMPLIDO && a.getSlaComplianceRecord() != null
                        && a.getSlaComplianceRecord().getId().equals(recordId))
                .map(a -> a.getSeverity())
                .toList());
    }
}
