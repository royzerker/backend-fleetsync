package com.fleetsync.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.transaction.support.TransactionTemplate;

import com.fleetsync.entity.Contract;
import com.fleetsync.entity.Vehicle;
import com.fleetsync.entity.enums.AlertStatus;
import com.fleetsync.entity.enums.AlertType;
import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.entity.enums.DocumentType;
import com.fleetsync.entity.enums.VehicleStatus;
import com.fleetsync.repository.AlertRepository;
import com.fleetsync.repository.ClientRepository;
import com.fleetsync.repository.ContractRepository;
import com.fleetsync.repository.MaintenanceRecordRepository;
import com.fleetsync.repository.UserAccountRepository;
import com.fleetsync.repository.VehicleRepository;
import com.fleetsync.repository.VehicleStatusHistoryRepository;
import com.fleetsync.support.AbstractWebIntegrationTest;
import com.jayway.jsonpath.JsonPath;

/** PRD-05 §11 (casos 1–5), advertencia de contrato, alertas y DocumentExpiryJob (PRD-09). */
class MaintenanceIT extends AbstractWebIntegrationTest {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private MaintenanceRecordRepository maintenanceRepository;

    @Autowired
    private VehicleStatusHistoryRepository historyRepository;

    @Autowired
    private ContractRepository contractRepository;

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private UserAccountRepository userRepository;

    @Autowired
    private AlertRepository alertRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    void start_onRentedVehicle_returns422() throws Exception {
        Vehicle vehicle = newVehicle(v -> v.setStatus(VehicleStatus.ALQUILADO));
        Session operator = login(OPERADOR);
        String id = schedule(operator, vehicle.getId(), today());

        mockMvc.perform(withToken(post("/api/v1/maintenance-records/{id}/start", id), operator))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VEHICLE_RENTED"));
    }

    @Test
    void start_movesVehicleToMaintenanceAndWritesHistory() throws Exception {
        Vehicle vehicle = newVehicle(v -> { });
        Session operator = login(OPERADOR);
        String id = schedule(operator, vehicle.getId(), today());
        long historyBefore = historyCount(vehicle.getId());

        mockMvc.perform(withToken(post("/api/v1/maintenance-records/{id}/start", id), operator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EN_PROCESO"))
                .andExpect(jsonPath("$.vehicleStatus").value("MANTENIMIENTO"))
                .andExpect(jsonPath("$.mileageKm").value(10_000));

        assertThat(vehicleStatus(vehicle.getId())).isEqualTo(VehicleStatus.MANTENIMIENTO);
        assertThat(historyCount(vehicle.getId())).isEqualTo(historyBefore + 1);
    }

    @Test
    void complete_withAnotherInProgress_keepsMaintenance_thenReleases() throws Exception {
        Vehicle vehicle = newVehicle(v -> { });
        Session operator = login(OPERADOR);
        String first = schedule(operator, vehicle.getId(), today());
        String second = schedule(operator, vehicle.getId(), today());
        mockMvc.perform(withToken(post("/api/v1/maintenance-records/{id}/start", first), operator)).andExpect(status().isOk());
        mockMvc.perform(withToken(post("/api/v1/maintenance-records/{id}/start", second), operator)).andExpect(status().isOk());

        complete(operator, first, "{\"cost\": 350.00, \"mileageKm\": 10050}");
        assertThat(vehicleStatus(vehicle.getId())).isEqualTo(VehicleStatus.MANTENIMIENTO);

        complete(operator, second, "{\"cost\": 120.00, \"mileageKm\": 10020}");
        Vehicle released = vehicleRepository.findById(vehicle.getId()).orElseThrow();
        assertThat(released.getStatus()).isEqualTo(VehicleStatus.DISPONIBLE);
        // Caso 4: el kilometraje solo aumenta (10 050 > 10 020).
        assertThat(released.getMileageKm()).isEqualTo(10_050);

        mockMvc.perform(withToken(get("/api/v1/vehicles/{id}/maintenance-records", vehicle.getId()), operator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCost").value(470.00))
                .andExpect(jsonPath("$.completedCount").value(2));
    }

    @Test
    void update_completed_returns422_andOutOfServiceNeedsReason() throws Exception {
        Vehicle vehicle = newVehicle(v -> { });
        Session operator = login(OPERADOR);
        String id = schedule(operator, vehicle.getId(), today());
        mockMvc.perform(withToken(post("/api/v1/maintenance-records/{id}/start", id), operator)).andExpect(status().isOk());

        mockMvc.perform(withToken(post("/api/v1/maintenance-records/{id}/complete", id), operator)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"outOfService\": true}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("OUT_OF_SERVICE_REASON_REQUIRED"));
        complete(operator, id, "{\"cost\": 0, \"outOfService\": true, \"outOfServiceReason\": \"Motor dañado\"}");
        assertThat(vehicleStatus(vehicle.getId())).isEqualTo(VehicleStatus.FUERA_DE_SERVICIO);

        mockMvc.perform(withToken(put("/api/v1/maintenance-records/{id}", id), operator)
                        .contentType(MediaType.APPLICATION_JSON).content(saveBody(vehicle.getId(), today(), false)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
    }

    @Test
    void schedule_duringContract_warnsUntilConfirmed() throws Exception {
        Vehicle vehicle = newVehicle(v -> v.setStatus(VehicleStatus.ALQUILADO));
        transactionTemplate.executeWithoutResult(tx -> {
            Contract contract = new Contract();
            contract.setContractNumber("MT-" + System.nanoTime() % 1_000_000_000L);
            contract.setClient(clientRepository.findByDocumentTypeAndDocumentNumber(DocumentType.DNI, "41235678").orElseThrow());
            contract.setVehicle(vehicleRepository.findById(vehicle.getId()).orElseThrow());
            contract.setCreatedBy(userRepository.findByEmailIgnoreCase(OPERADOR).orElseThrow());
            contract.setStartDate(today().minusDays(2));
            contract.setEndDate(today().plusDays(10));
            contract.setDailyRate(new BigDecimal("80.00"));
            contract.setTotalAmount(new BigDecimal("1040.00"));
            contract.setStatus(ContractStatus.ACTIVO);
            contractRepository.save(contract);
        });
        Session operator = login(OPERADOR);

        mockMvc.perform(withToken(post("/api/v1/maintenance-records"), operator).contentType(MediaType.APPLICATION_JSON)
                        .content(saveBody(vehicle.getId(), today().plusDays(3), false)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MAINTENANCE_OVERLAPS_CONTRACT"));
        mockMvc.perform(withToken(post("/api/v1/maintenance-records"), operator).contentType(MediaType.APPLICATION_JSON)
                        .content(saveBody(vehicle.getId(), today().plusDays(3), true)))
                .andExpect(status().isCreated());
    }

    @Test
    void reminderJob_raisesAlertOnce_andStartResolvesIt() throws Exception {
        Vehicle vehicle = newVehicle(v -> { });
        Session operator = login(OPERADOR);
        Session admin = login(ADMIN);
        String id = schedule(operator, vehicle.getId(), today().plusDays(2));

        mockMvc.perform(withToken(post("/api/v1/admin/jobs/maintenance-reminder/run"), admin)).andExpect(status().isOk());
        mockMvc.perform(withToken(post("/api/v1/admin/jobs/maintenance-reminder/run"), admin)).andExpect(status().isOk());
        assertThat(alertStatuses(UUID.fromString(id))).containsExactly(AlertStatus.ABIERTA);

        mockMvc.perform(withToken(post("/api/v1/maintenance-records/{id}/start", id), operator)).andExpect(status().isOk());
        assertThat(alertStatuses(UUID.fromString(id))).containsExactly(AlertStatus.RESUELTA);
    }

    @Test
    void documentExpiryJob_alertsExpiringAndExpiredDocumentsOnce() throws Exception {
        Vehicle vehicle = newVehicle(v -> {
            v.setSoatExpiry(today().plusDays(5));
            v.setTechnicalReviewExpiry(today().minusDays(1));
            v.setInsuranceExpiry(today().plusYears(1));
        });
        Session admin = login(ADMIN);

        mockMvc.perform(withToken(post("/api/v1/admin/jobs/document-expiry/run"), admin)).andExpect(status().isOk());
        mockMvc.perform(withToken(post("/api/v1/admin/jobs/document-expiry/run"), admin)).andExpect(status().isOk());

        Long count = transactionTemplate.execute(tx -> alertRepository.findAll().stream()
                .filter(a -> a.getAlertType() == AlertType.DOCUMENTO_VEHICULO_POR_VENCER && a.getVehicle() != null
                        && a.getVehicle().getId().equals(vehicle.getId()))
                .count());
        assertThat(count).isEqualTo(2L);
        mockMvc.perform(withToken(get("/api/v1/alerts").param("type", "DOCUMENTO_VEHICULO_POR_VENCER")
                        .param("severity", "CRITICA").param("size", "100"), admin))
                .andExpect(jsonPath("$.content[*].title",
                        org.hamcrest.Matchers.hasItem(org.hamcrest.Matchers.startsWith("Revisión técnica de " + vehicle.getPlate()))));
    }

    @Test
    void seedHilux_completingReleasesVehicle_andFinanceCannotRead() throws Exception {
        UUID hiluxMaintenance = transactionTemplate.execute(tx -> maintenanceRepository.findAll().stream()
                .filter(m -> m.getVehicle().getPlate().equals("HLX-900") && m.getStatus().name().equals("EN_PROCESO"))
                .findFirst().orElseThrow().getId());
        Session operator = login(OPERADOR);

        complete(operator, hiluxMaintenance.toString(), "{\"cost\": 480.00, \"mileageKm\": 5000, \"nextServiceKm\": 10000}");
        assertThat(vehicleRepository.findByPlate("HLX-900").orElseThrow().getStatus()).isEqualTo(VehicleStatus.DISPONIBLE);

        mockMvc.perform(withToken(get("/api/v1/maintenance-records"), login(FINANZAS))).andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------ auxiliares

    private static LocalDate today() {
        return LocalDate.now(LIMA);
    }

    private String schedule(Session session, UUID vehicleId, LocalDate date) throws Exception {
        String body = mockMvc.perform(withToken(post("/api/v1/maintenance-records"), session)
                        .contentType(MediaType.APPLICATION_JSON).content(saveBody(vehicleId, date, true)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PROGRAMADO"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private void complete(Session session, String id, String body) throws Exception {
        mockMvc.perform(withToken(post("/api/v1/maintenance-records/{id}/complete", id), session)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETADO"));
    }

    private String saveBody(UUID vehicleId, LocalDate date, boolean confirm) {
        return json("vehicleId", vehicleId, "maintenanceType", "PREVENTIVO", "scheduledDate", date.toString(),
                "workshopName", "Taller de prueba", "description", "Cambio de aceite", "confirmOverlap", confirm);
    }

    private Vehicle newVehicle(Consumer<Vehicle> customizer) {
        return transactionTemplate.execute(tx -> {
            Vehicle template = vehicleRepository.findByPlate("QRS-321").orElseThrow();
            ThreadLocalRandom random = ThreadLocalRandom.current();
            Vehicle vehicle = new Vehicle();
            vehicle.setPlate("M" + (char) ('A' + random.nextInt(26)) + (char) ('A' + random.nextInt(26)) + "-"
                    + random.nextInt(100, 1000));
            vehicle.setModel(template.getModel());
            vehicle.setCategory(template.getCategory());
            vehicle.setManufactureYear((short) 2024);
            vehicle.setDailyRate(new BigDecimal("80.00"));
            vehicle.setMileageKm(10_000);
            vehicle.setStatus(VehicleStatus.DISPONIBLE);
            customizer.accept(vehicle);
            return vehicleRepository.save(vehicle);
        });
    }

    private VehicleStatus vehicleStatus(UUID id) {
        return vehicleRepository.findById(id).orElseThrow().getStatus();
    }

    private long historyCount(UUID vehicleId) {
        Long count = transactionTemplate.execute(tx -> historyRepository.findAll().stream()
                .filter(h -> h.getVehicle().getId().equals(vehicleId)).count());
        return count == null ? 0 : count;
    }

    private java.util.List<AlertStatus> alertStatuses(UUID maintenanceId) {
        return transactionTemplate.execute(tx -> alertRepository.findAll().stream()
                .filter(a -> a.getAlertType() == AlertType.MANTENIMIENTO_PROGRAMADO && a.getMaintenanceRecord() != null
                        && a.getMaintenanceRecord().getId().equals(maintenanceId))
                .map(a -> a.getStatus())
                .toList());
    }
}
