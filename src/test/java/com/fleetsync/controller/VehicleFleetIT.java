package com.fleetsync.controller;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionTemplate;

import com.fleetsync.entity.Contract;
import com.fleetsync.entity.Vehicle;
import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.entity.enums.DocumentType;
import com.fleetsync.repository.ClientRepository;
import com.fleetsync.repository.ContractRepository;
import com.fleetsync.repository.UserAccountRepository;
import com.fleetsync.repository.VehicleCategoryRepository;
import com.fleetsync.repository.VehicleRepository;
import com.fleetsync.support.AbstractWebIntegrationTest;
import com.jayway.jsonpath.JsonPath;

/** PRD-03 §11 (casos 1–8) + catálogos, imágenes y permisos. */
class VehicleFleetIT extends AbstractWebIntegrationTest {

    private static final byte[] PNG = { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13, 'I', 'H', 'D', 'R' };

    @Autowired
    private VehicleCategoryRepository categoryRepository;

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private ContractRepository contractRepository;

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private UserAccountRepository userRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    // ------------------------------------------------------------------ alta y edición

    @Test
    void create_duplicatePlate_returns409() throws Exception {
        Session admin = login(ADMIN);
        String plate = newPlate();
        createVehicle(admin, plate, Map.of());

        mockMvc.perform(withToken(post("/api/v1/vehicles"), admin).contentType(MediaType.APPLICATION_JSON)
                        .content(vehicleJson(plate, Map.of())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLATE_ALREADY_EXISTS"));
    }

    @Test
    void create_normalizesPlateAndRecordsInitialHistory() throws Exception {
        Session admin = login(ADMIN);
        String plate = newPlate();
        String id = createVehicle(admin, plate.toLowerCase(), Map.of());

        mockMvc.perform(withToken(get("/api/v1/vehicles/{id}", id), admin))
                .andExpect(jsonPath("$.plate").value(plate))
                .andExpect(jsonPath("$.status").value("DISPONIBLE"))
                .andExpect(jsonPath("$.version").value(0));
        mockMvc.perform(withToken(get("/api/v1/vehicles/{id}/status-history", id), admin))
                .andExpect(jsonPath("$.content[0].previousStatus").doesNotExist())
                .andExpect(jsonPath("$.content[0].newStatus").value("DISPONIBLE"));
    }

    @Test
    void create_invalidPlateFormat_returns400() throws Exception {
        mockMvc.perform(withToken(post("/api/v1/vehicles"), login(ADMIN)).contentType(MediaType.APPLICATION_JSON)
                        .content(vehicleJson("AB-12", Map.of())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", hasItem("plate")));
    }

    @Test
    void create_asRented_returns422() throws Exception {
        mockMvc.perform(withToken(post("/api/v1/vehicles"), login(ADMIN)).contentType(MediaType.APPLICATION_JSON)
                        .content(vehicleJson(newPlate(), Map.of("initialStatus", "ALQUILADO"))))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_INITIAL_STATUS"));
    }

    @Test
    void update_withStaleVersion_returns409() throws Exception {
        Session admin = login(ADMIN);
        String id = createVehicle(admin, newPlate(), Map.of());
        String body = updateJson(id, admin, Map.of("dailyRate", 150.0));

        mockMvc.perform(withToken(put("/api/v1/vehicles/{id}", id), admin).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1));
        // Mismo body (versión 0) por segunda vez
        mockMvc.perform(withToken(put("/api/v1/vehicles/{id}", id), admin).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
    }

    @Test
    void update_mileageDecrease_onlyAdmin() throws Exception {
        Session admin = login(ADMIN);
        String id = createVehicle(admin, newPlate(), Map.of("mileageKm", 10000));

        mockMvc.perform(withToken(put("/api/v1/vehicles/{id}", id), login(OPERADOR)).contentType(MediaType.APPLICATION_JSON)
                        .content(updateJson(id, admin, Map.of("mileageKm", 9000))))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("MILEAGE_DECREASE_NOT_ALLOWED"));
        mockMvc.perform(withToken(put("/api/v1/vehicles/{id}", id), admin).contentType(MediaType.APPLICATION_JSON)
                        .content(updateJson(id, admin, Map.of("mileageKm", 9000))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mileageKm").value(9000));
    }

    // ------------------------------------------------------------------ estados

    @Test
    void changeStatus_toRented_returns422() throws Exception {
        Session admin = login(ADMIN);
        String id = createVehicle(admin, newPlate(), Map.of());

        mockMvc.perform(withToken(post("/api/v1/vehicles/{id}/status", id), login(OPERADOR))
                        .contentType(MediaType.APPLICATION_JSON).content(json("status", "ALQUILADO", "reason", "x")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
    }

    @Test
    void changeStatus_writesHistoryWithUserAndReason() throws Exception {
        Session admin = login(ADMIN);
        String id = createVehicle(admin, newPlate(), Map.of());

        mockMvc.perform(withToken(post("/api/v1/vehicles/{id}/status", id), login(OPERADOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("status", "MANTENIMIENTO", "reason", "Cambio de pastillas de freno")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("MANTENIMIENTO"));

        mockMvc.perform(withToken(get("/api/v1/vehicles/{id}/status-history", id), admin))
                .andExpect(jsonPath("$.content[0].previousStatus").value("DISPONIBLE"))
                .andExpect(jsonPath("$.content[0].newStatus").value("MANTENIMIENTO"))
                .andExpect(jsonPath("$.content[0].reason").value("Cambio de pastillas de freno"))
                .andExpect(jsonPath("$.content[0].changedBy").value("Luis Operador"));
    }

    @Test
    void changeStatus_withPendingRequest_returns422() throws Exception {
        Session admin = login(ADMIN);
        String plate = newPlate();
        String id = createVehicle(admin, plate, Map.of());
        createPendingContract(plate);

        mockMvc.perform(withToken(post("/api/v1/vehicles/{id}/status", id), admin)
                        .contentType(MediaType.APPLICATION_JSON).content(json("status", "MANTENIMIENTO", "reason", "Revisión")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VEHICLE_HAS_PENDING_CONTRACT"));
    }

    @Test
    void deactivate_rentedVehicle_returns422() throws Exception {
        String rentedId = vehicleRepository.findByPlate("ABC-123").orElseThrow().getId().toString();

        mockMvc.perform(withToken(delete("/api/v1/vehicles/{id}", rentedId), login(ADMIN)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VEHICLE_IN_USE"));
    }

    // ------------------------------------------------------------------ catálogo de alquiler

    @Test
    void rentalCatalog_excludesPendingExpiredAndUnavailable_andHidesSensitiveData() throws Exception {
        Session admin = login(ADMIN);
        String available = createVehicle(admin, newPlate(), Map.of("dailyRate", 77.77));
        String pendingPlate = newPlate();
        String pending = createVehicle(admin, pendingPlate, Map.of("dailyRate", 77.77));
        createPendingContract(pendingPlate);
        String expired = createVehicle(admin, newPlate(),
                Map.of("dailyRate", 77.77, "soatExpiry", LocalDate.now().minusDays(1).toString()));
        Session client = login(CLIENTE);

        String body = mockMvc.perform(withToken(get("/api/v1/rental-catalog/vehicles")
                        .param("minRate", "77.77").param("maxRate", "77.77").param("size", "50"), client))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].plate").doesNotExist())
                .andExpect(jsonPath("$.content[*].gpsDeviceId").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        List<String> ids = JsonPath.read(body, "$.content[*].id");
        org.assertj.core.api.Assertions.assertThat(ids).contains(available).doesNotContain(pending, expired);

        mockMvc.perform(withToken(get("/api/v1/rental-catalog/vehicles/{id}", pending), client))
                .andExpect(status().isNotFound());
    }

    @Test
    void rentalCatalog_isInvalidatedWhenStatusChanges() throws Exception {
        Session admin = login(ADMIN);
        String id = createVehicle(admin, newPlate(), Map.of("dailyRate", 66.66));
        Session client = login(CLIENTE);
        mockMvc.perform(withToken(get("/api/v1/rental-catalog/vehicles").param("minRate", "66.66").param("maxRate", "66.66"), client))
                .andExpect(jsonPath("$.content[*].id", hasItem(id)));

        mockMvc.perform(withToken(post("/api/v1/vehicles/{id}/status", id), admin)
                        .contentType(MediaType.APPLICATION_JSON).content(json("status", "FUERA_DE_SERVICIO", "reason", "Choque")))
                .andExpect(status().isOk());

        mockMvc.perform(withToken(get("/api/v1/rental-catalog/vehicles").param("minRate", "66.66").param("maxRate", "66.66"), client))
                .andExpect(jsonPath("$.content[*].id", not(hasItem(id))));
    }

    // ------------------------------------------------------------------ permisos

    @Test
    void permissions_byRole() throws Exception {
        Session client = login(CLIENTE);
        mockMvc.perform(withToken(get("/api/v1/vehicles"), client)).andExpect(status().isForbidden());
        // El portal filtra el catálogo por categoría: el cliente puede listarlas, no las marcas
        mockMvc.perform(withToken(get("/api/v1/vehicle-categories"), client)).andExpect(status().isOk());
        mockMvc.perform(withToken(get("/api/v1/vehicle-brands"), client)).andExpect(status().isForbidden());
        Session finance = login(FINANZAS);
        mockMvc.perform(withToken(get("/api/v1/vehicles"), finance)).andExpect(status().isOk());
        mockMvc.perform(withToken(post("/api/v1/vehicles"), finance).contentType(MediaType.APPLICATION_JSON)
                        .content(vehicleJson(newPlate(), Map.of())))
                .andExpect(status().isForbidden());
        mockMvc.perform(withToken(get("/api/v1/rental-catalog/vehicles"), finance)).andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------ catálogos

    @Test
    void brands_duplicateIgnoringCase_returns409() throws Exception {
        mockMvc.perform(withToken(post("/api/v1/vehicle-brands"), login(ADMIN)).contentType(MediaType.APPLICATION_JSON)
                        .content(json("name", "toyota")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BRAND_ALREADY_EXISTS"));
    }

    @Test
    void categories_codeIsUppercased_andOperatorCannotManage() throws Exception {
        String code = "CAT" + ThreadLocalRandom.current().nextInt(1000, 9999);
        mockMvc.perform(withToken(post("/api/v1/vehicle-categories"), login(ADMIN)).contentType(MediaType.APPLICATION_JSON)
                        .content(json("code", code.toLowerCase(), "name", "Categoría prueba")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(code));
        mockMvc.perform(withToken(post("/api/v1/vehicle-categories"), login(OPERADOR)).contentType(MediaType.APPLICATION_JSON)
                        .content(json("code", "OTRA", "name", "Otra")))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------ imágenes

    @Test
    void images_firstUploadIsPrimary_publicUrlServes_andTextIsRejected() throws Exception {
        Session admin = login(ADMIN);
        String id = createVehicle(admin, newPlate(), Map.of());

        String body = mockMvc.perform(withToken(multipart("/api/v1/vehicles/{id}/images", id)
                        .file(new MockMultipartFile("file", "foto.png", "image/png", PNG)), admin))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].primary").value(true))
                .andExpect(jsonPath("$[0].url", startsWith("/uploads/vehicles/" + id + "/")))
                .andReturn().getResponse().getContentAsString();
        String url = JsonPath.read(body, "$[0].url");
        mockMvc.perform(get(url)).andExpect(status().isOk());

        mockMvc.perform(withToken(multipart("/api/v1/vehicles/{id}/images", id)
                        .file(new MockMultipartFile("file", "falsa.png", "image/png", "no soy imagen".getBytes())), admin))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_IMAGE_TYPE"));

        mockMvc.perform(withToken(get("/api/v1/vehicles").param("q", "T").param("size", "100"), admin))
                .andExpect(jsonPath("$.content[?(@.id == '" + id + "')].primaryImageUrl").value(hasItem(url)));
    }

    // ------------------------------------------------------------------ utilidades

    private String createVehicle(Session session, String plate, Map<String, Object> overrides) throws Exception {
        String body = mockMvc.perform(withToken(post("/api/v1/vehicles"), session).contentType(MediaType.APPLICATION_JSON)
                        .content(vehicleJson(plate, overrides)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private String vehicleJson(String plate, Map<String, Object> overrides) throws Exception {
        String brands = mockMvc.perform(withToken(get("/api/v1/vehicle-brands"), login(ADMIN)))
                .andReturn().getResponse().getContentAsString();
        String modelId = JsonPath.<List<String>>read(brands, "$[?(@.name == 'Toyota')].models[0].id").get(0);
        String categoryId = categoryRepository.findByCode("SEDAN").orElseThrow().getId().toString();
        var data = new java.util.LinkedHashMap<String, Object>();
        data.put("modelId", modelId);
        data.put("categoryId", categoryId);
        data.put("plate", plate);
        data.put("manufactureYear", 2024);
        data.put("dailyRate", 100.0);
        data.put("transmission", "AUTOMATICA");
        data.putAll(overrides);
        return jsonMapper.writeValueAsString(data);
    }

    private String updateJson(String id, Session session, Map<String, Object> overrides) throws Exception {
        String current = mockMvc.perform(withToken(get("/api/v1/vehicles/{id}", id), session))
                .andReturn().getResponse().getContentAsString();
        var data = new java.util.LinkedHashMap<String, Object>();
        data.put("modelId", JsonPath.read(current, "$.modelId"));
        data.put("categoryId", JsonPath.read(current, "$.categoryId"));
        data.put("manufactureYear", JsonPath.read(current, "$.manufactureYear"));
        data.put("fuelType", JsonPath.read(current, "$.fuelType"));
        data.put("transmission", JsonPath.read(current, "$.transmission"));
        data.put("seats", JsonPath.read(current, "$.seats"));
        data.put("mileageKm", JsonPath.read(current, "$.mileageKm"));
        data.put("dailyRate", JsonPath.read(current, "$.dailyRate"));
        data.put("version", JsonPath.read(current, "$.version"));
        data.putAll(overrides);
        return jsonMapper.writeValueAsString(data);
    }

    /** Solicitud PENDIENTE directa en BD (el flujo de contratos llega en la etapa 8). */
    private void createPendingContract(String plate) {
        transactionTemplate.executeWithoutResult(tx -> {
            Vehicle vehicle = vehicleRepository.findByPlate(plate).orElseThrow();
            Contract contract = new Contract();
            contract.setContractNumber("TST-" + ThreadLocalRandom.current().nextInt(100000, 999999));
            contract.setClient(clientRepository.findByDocumentTypeAndDocumentNumber(DocumentType.DNI, "41235678").orElseThrow());
            contract.setVehicle(vehicle);
            contract.setCreatedBy(userRepository.findByEmailIgnoreCase(OPERADOR).orElseThrow());
            contract.setStartDate(LocalDate.now().plusDays(5));
            contract.setEndDate(LocalDate.now().plusDays(10));
            contract.setDailyRate(vehicle.getDailyRate());
            contract.setTotalAmount(vehicle.getDailyRate().multiply(BigDecimal.valueOf(6)));
            contract.setStatus(ContractStatus.PENDIENTE);
            contractRepository.save(contract);
        });
    }

    private static String newPlate() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        char a = (char) ('A' + random.nextInt(26));
        char b = (char) ('A' + random.nextInt(26));
        return "T" + a + b + "-" + random.nextInt(100, 1000);
    }
}
