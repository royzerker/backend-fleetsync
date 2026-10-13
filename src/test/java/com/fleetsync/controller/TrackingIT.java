package com.fleetsync.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import com.fleetsync.entity.Vehicle;
import com.fleetsync.entity.VehicleTelemetry;
import com.fleetsync.repository.VehicleRepository;
import com.fleetsync.repository.VehicleTelemetryRepository;
import com.fleetsync.support.AbstractWebIntegrationTest;

/** PRD-04 §12 (casos 1–4 y 8) + snapshot, recorrido, lote y permisos. */
class TrackingIT extends AbstractWebIntegrationTest {

    private static final String DEVICE_KEY = "test-device-key";

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private VehicleTelemetryRepository telemetryRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    // ------------------------------------------------------------------ ingesta (casos 1–4)

    @Test
    void ingest_invalidOrMissingKey_returns401() throws Exception {
        String body = reading(device("XYZ-789"), "-12.05", "-77.04", Instant.now());
        mockMvc.perform(post("/api/v1/tracking/telemetry").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/tracking/telemetry").header("X-Device-Key", "otra-key")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_DEVICE_KEY"));
    }

    @Test
    void ingest_unknownDevice_returns404() throws Exception {
        mockMvc.perform(device(post("/api/v1/tracking/telemetry"))
                        .content(reading("IMEI-NO-EXISTE", "-12.05", "-77.04", Instant.now())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("DEVICE_NOT_REGISTERED"));
    }

    @Test
    void ingest_validReading_movesVehicleWithoutTouchingVersion() throws Exception {
        String gps = device("ABC-123");
        Integer versionBefore = vehicle("ABC-123").getVersion();
        long rowsBefore = telemetryRows("ABC-123");
        Instant recordedAt = Instant.now().plusSeconds(60).truncatedTo(ChronoUnit.MILLIS);

        mockMvc.perform(device(post("/api/v1/tracking/telemetry")).content(reading(gps, "-12.100001", "-77.020002", recordedAt)))
                .andExpect(status().isAccepted());

        Vehicle vehicle = vehicle("ABC-123");
        assertThat(vehicle.getCurrentLatitude()).isEqualByComparingTo("-12.100001");
        assertThat(vehicle.getCurrentLongitude()).isEqualByComparingTo("-77.020002");
        assertThat(vehicle.getLastLocationAt()).isEqualTo(recordedAt);
        assertThat(vehicle.getVersion()).as("la telemetría no debe chocar con ediciones (@Version)").isEqualTo(versionBefore);
        assertThat(telemetryRows("ABC-123")).isEqualTo(rowsBefore + 1);
    }

    @Test
    void ingest_olderReading_isStoredButDoesNotMoveVehicle() throws Exception {
        String gps = device("LMN-456");
        Instant latest = Instant.now().plusSeconds(90).truncatedTo(ChronoUnit.MILLIS);
        mockMvc.perform(device(post("/api/v1/tracking/telemetry")).content(reading(gps, "-12.090000", "-77.050000", latest)))
                .andExpect(status().isAccepted());
        long rows = telemetryRows("LMN-456");

        mockMvc.perform(device(post("/api/v1/tracking/telemetry"))
                        .content(reading(gps, "-12.200000", "-77.100000", Instant.now().minusSeconds(3600))))
                .andExpect(status().isAccepted());

        Vehicle vehicle = vehicle("LMN-456");
        assertThat(vehicle.getCurrentLatitude()).isEqualByComparingTo("-12.090000");
        assertThat(vehicle.getLastLocationAt()).isEqualTo(latest);
        assertThat(telemetryRows("LMN-456")).isEqualTo(rows + 1);
    }

    @Test
    void ingest_recordedAtTooFarInFutureOrOutOfRange_isRejected() throws Exception {
        String gps = device("XYZ-789");
        mockMvc.perform(device(post("/api/v1/tracking/telemetry"))
                        .content(reading(gps, "-12.05", "-77.04", Instant.now().plusSeconds(600))))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_RECORDED_AT"));
        mockMvc.perform(device(post("/api/v1/tracking/telemetry"))
                        .content(reading(gps, "-95", "-77.04", Instant.now())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void ingestBatch_acceptsUpTo100() throws Exception {
        String gps = device("XYZ-789");
        long rows = telemetryRows("XYZ-789");
        Instant base = Instant.now().minusSeconds(120);
        String batch = jsonMapper.writeValueAsString(Map.of("readings", List.of(
                readingMap(gps, "-12.121100", "-77.030100", base.plusSeconds(10)),
                readingMap(gps, "-12.121200", "-77.030200", base))));

        mockMvc.perform(device(post("/api/v1/tracking/telemetry/batch")).content(batch)).andExpect(status().isAccepted());
        assertThat(telemetryRows("XYZ-789")).isEqualTo(rows + 2);

        List<Map<String, Object>> tooMany = java.util.stream.IntStream.range(0, 101)
                .mapToObj(i -> readingMap(gps, "-12.12", "-77.03", base)).toList();
        mockMvc.perform(device(post("/api/v1/tracking/telemetry/batch"))
                        .content(jsonMapper.writeValueAsString(Map.of("readings", tooMany))))
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------ consultas

    @Test
    void positions_useCachedSpeedAndHeading_evenWithNanosecondTimestamps() throws Exception {
        String gps = device("XYZ-789");
        // Regresión: PostgreSQL redondea a microsegundos; la caché no debe parecer más antigua que la BD.
        Instant recordedAt = Instant.now().plusSeconds(30).truncatedTo(ChronoUnit.SECONDS).plusNanos(717_500);
        mockMvc.perform(device(post("/api/v1/tracking/telemetry")).content(reading(gps, "-12.111111", "-77.022222", recordedAt)))
                .andExpect(status().isAccepted());

        mockMvc.perform(withToken(get("/api/v1/tracking/positions"), login(OPERADOR)))
                .andExpect(jsonPath("$[?(@.plate == 'XYZ-789')].headingDeg", hasItem(90)))
                .andExpect(jsonPath("$[?(@.plate == 'XYZ-789')].speedKmh", hasItem(35.5)));
    }

    @Test
    void positions_operatorSeesFleetWithContract_financeAndClientForbidden() throws Exception {
        mockMvc.perform(withToken(get("/api/v1/tracking/positions"), login(OPERADOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].plate", hasItem("ABC-123")))
                .andExpect(jsonPath("$[?(@.plate == 'ABC-123')].contractNumber", hasItem("CTR-2026-001042")))
                .andExpect(jsonPath("$[?(@.plate == 'ABC-123')].clientName", hasItem("Carlos Ramirez")));
        mockMvc.perform(withToken(get("/api/v1/tracking/positions").param("status", "MANTENIMIENTO"), login(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].status", org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("MANTENIMIENTO"))));
        mockMvc.perform(withToken(get("/api/v1/tracking/positions"), login(FINANZAS))).andExpect(status().isForbidden());
        mockMvc.perform(withToken(get("/api/v1/tracking/positions"), login(CLIENTE))).andExpect(status().isForbidden());
    }

    @Test
    void route_returnsOrderedPoints_andRejectsRangesOver7Days() throws Exception {
        String gps = device("QRS-321");
        Instant base = Instant.now().minusSeconds(600).truncatedTo(ChronoUnit.SECONDS);
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(device(post("/api/v1/tracking/telemetry"))
                            .content(reading(gps, "-12.07" + i, "-77.03" + i, base.plusSeconds(i * 10L))))
                    .andExpect(status().isAccepted());
        }
        String vehicleId = vehicle("QRS-321").getId().toString();
        Session operator = login(OPERADOR);

        mockMvc.perform(withToken(get("/api/v1/tracking/vehicles/{id}/route", vehicleId)
                        .param("from", base.minusSeconds(1).toString()).param("to", base.plusSeconds(30).toString()), operator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPoints").value(3))
                .andExpect(jsonPath("$.sampled").value(false))
                .andExpect(jsonPath("$.points[0].latitude").value(-12.070))
                .andExpect(jsonPath("$.points[2].latitude").value(-12.072));

        mockMvc.perform(withToken(get("/api/v1/tracking/vehicles/{id}/route", vehicleId)
                        .param("from", base.minusSeconds(8 * 86400L).toString()).param("to", base.toString()), operator))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_ROUTE_RANGE"));
    }

    // ------------------------------------------------------------------ purga (caso 8)

    @Test
    void purge_deletesOnlyReadingsOlderThanRetention() throws Exception {
        Vehicle hilux = vehicle("HLX-900");
        transactionTemplate.executeWithoutResult(tx -> {
            telemetryRepository.save(telemetry(hilux, Instant.now().minus(120, ChronoUnit.DAYS)));
            telemetryRepository.save(telemetry(hilux, Instant.now().minus(10, ChronoUnit.DAYS)));
        });

        mockMvc.perform(withToken(post("/api/v1/admin/jobs/telemetry-purge/run"), login(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true));

        Instant cutoff = Instant.now().minus(90, ChronoUnit.DAYS);
        assertThat(telemetryRepository.countByVehicleIdAndRecordedAtBetween(hilux.getId(), Instant.EPOCH, cutoff)).isZero();
        assertThat(telemetryRepository.countByVehicleIdAndRecordedAtBetween(hilux.getId(), cutoff, Instant.now())).isPositive();
    }

    // ------------------------------------------------------------------ auxiliares

    /** Asigna un dispositivo de prueba al vehículo (si no tiene) y lo devuelve. */
    private String device(String plate) {
        return transactionTemplate.execute(tx -> {
            Vehicle vehicle = vehicleRepository.findByPlate(plate).orElseThrow();
            if (vehicle.getGpsDeviceId() == null) {
                vehicle.setGpsDeviceId("IT-" + plate);
            }
            return vehicle.getGpsDeviceId();
        });
    }

    private Vehicle vehicle(String plate) {
        return vehicleRepository.findByPlate(plate).orElseThrow();
    }

    private long telemetryRows(String plate) {
        return telemetryRepository.countByVehicleIdAndRecordedAtBetween(vehicle(plate).getId(),
                Instant.EPOCH, Instant.now().plusSeconds(3600));
    }

    private static MockHttpServletRequestBuilder device(MockHttpServletRequestBuilder request) {
        return request.header("X-Device-Key", DEVICE_KEY).contentType(MediaType.APPLICATION_JSON);
    }

    private String reading(String gps, String lat, String lng, Instant recordedAt) {
        return jsonMapper.writeValueAsString(readingMap(gps, lat, lng, recordedAt));
    }

    private static Map<String, Object> readingMap(String gps, String lat, String lng, Instant recordedAt) {
        return Map.of("gpsDeviceId", gps, "latitude", new BigDecimal(lat), "longitude", new BigDecimal(lng),
                "speedKmh", 35.5, "headingDeg", 90, "odometerKm", 1, "fuelLevelPct", 60, "engineOn", true,
                "recordedAt", recordedAt.toString());
    }

    private static VehicleTelemetry telemetry(Vehicle vehicle, Instant recordedAt) {
        VehicleTelemetry telemetry = new VehicleTelemetry();
        telemetry.setVehicle(vehicle);
        telemetry.setLatitude(new BigDecimal("-12.0"));
        telemetry.setLongitude(new BigDecimal("-77.0"));
        telemetry.setRecordedAt(recordedAt);
        return telemetry;
    }
}
