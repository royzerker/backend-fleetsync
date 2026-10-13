package com.fleetsync.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.transaction.support.TransactionTemplate;

import com.fleetsync.entity.Contract;
import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.entity.enums.PeriodType;
import com.fleetsync.entity.enums.VehicleStatus;
import com.fleetsync.repository.ClientRepository;
import com.fleetsync.repository.ContractRepository;
import com.fleetsync.repository.MetricSnapshotRepository;
import com.fleetsync.repository.UserAccountRepository;
import com.fleetsync.repository.VehicleRepository;
import com.fleetsync.support.AbstractWebIntegrationTest;
import com.jayway.jsonpath.JsonPath;

/** PRD-10 §11: ocupación, caché, KpiSnapshotJob idempotente, pagos anulados, export y permisos. */
class DashboardReportIT extends AbstractWebIntegrationTest {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final String CACHE_KEY = "fleetsync:kpi:dashboard";

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private ContractRepository contractRepository;

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private UserAccountRepository userRepository;

    @Autowired
    private MetricSnapshotRepository snapshotRepository;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    void dashboard_occupancyMatchesFleet_andCardsFollowPermissions() throws Exception {
        String body = mockMvc.perform(withToken(get("/api/v1/dashboard"), login(OPERADOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maintenanceUpcoming").isNumber())
                .andExpect(jsonPath("$.pendingRequests").isNumber())
                .andExpect(jsonPath("$.recentAlerts").isArray())
                .andReturn().getResponse().getContentAsString();
        // Caso 1: ocupación = ALQUILADO / activos × 100 (con el seed: 3 de 5 = 60.00 %).
        List<?> vehicles = vehicleRepository.findAll().stream().filter(v -> v.isActive()).toList();
        long rented = vehicleRepository.findAll().stream()
                .filter(v -> v.isActive() && v.getStatus() == VehicleStatus.ALQUILADO).count();
        BigDecimal expected = BigDecimal.valueOf(rented * 100).divide(BigDecimal.valueOf(vehicles.size()), 2,
                java.math.RoundingMode.HALF_UP);
        assertThat(new BigDecimal(JsonPath.read(body, "$.occupancyRatePct").toString())).isEqualByComparingTo(expected);
        assertThat(((Number) JsonPath.read(body, "$.fleetTotal")).longValue()).isEqualTo(vehicles.size());
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isTrue();

        mockMvc.perform(withToken(get("/api/v1/dashboard"), login(FINANZAS)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maintenanceUpcoming").doesNotExist())
                .andExpect(jsonPath("$.delinquentClients").isNumber())
                .andExpect(jsonPath("$.revenueLast6Months.length()").value(6));
        mockMvc.perform(withToken(get("/api/v1/dashboard"), login(CLIENTE))).andExpect(status().isForbidden());
    }

    @Test
    void registeringPayment_evictsCache_andVoidedPaymentsAreExcluded() throws Exception {
        Session finance = login(FINANZAS);
        UUID invoiceId = newInvoice(login(ADMIN), new BigDecimal("500.00"));
        BigDecimal before = revenueThisMonth(finance);
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isTrue();

        String payment = mockMvc.perform(withToken(post("/api/v1/payments"), finance).contentType(MediaType.APPLICATION_JSON)
                        .content(json("invoiceId", invoiceId, "amount", 120, "paymentDate", today().toString(),
                                "paymentMethod", "YAPE", "operationReference", "OP-778899")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        // Caso 2: el pago invalida la caché (el aviso KPIS_CHANGED se prueba en RealtimeIT).
        waitUntilEvicted();
        assertThat(revenueThisMonth(finance)).isEqualByComparingTo(before.add(new BigDecimal("120")));

        mockMvc.perform(withToken(post("/api/v1/payments/{id}/void", (String) JsonPath.read(payment, "$.id")), finance)
                        .contentType(MediaType.APPLICATION_JSON).content(json("reason", "Pago duplicado")))
                .andExpect(status().isOk());
        waitUntilEvicted();
        // Caso 4: los pagos ANULADO no suman.
        assertThat(revenueThisMonth(finance)).isEqualByComparingTo(before);
        mockMvc.perform(withToken(get("/api/v1/reports/revenue").param("from", today().withDayOfMonth(1).toString())
                        .param("to", today().toString()).param("groupBy", "MENSUAL"), finance))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.series.length()").value(1))
                .andExpect(jsonPath("$.totalCollected").value(before.doubleValue()));
    }

    @Test
    void kpiSnapshotJob_twiceTheSameDay_savesSixSnapshots() throws Exception {
        Session admin = login(ADMIN);
        mockMvc.perform(withToken(post("/api/v1/admin/jobs/kpi-snapshot/run"), admin)).andExpect(status().isOk());
        mockMvc.perform(withToken(post("/api/v1/admin/jobs/kpi-snapshot/run"), admin)).andExpect(status().isOk());

        assertThat(snapshotRepository.countByPeriodTypeAndPeriodStart(PeriodType.DIARIO, today().minusDays(1))).isEqualTo(6);
        // El seed deja 90 días de historia para los reportes.
        mockMvc.perform(withToken(get("/api/v1/reports/occupancy").param("from", today().minusDays(30).toString())
                        .param("to", today().toString()), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.series.length()").value(30))
                .andExpect(jsonPath("$.average").isNumber())
                .andExpect(jsonPath("$.byCategory").isArray());
        mockMvc.perform(withToken(get("/api/v1/metrics/{code}/snapshots", "INGRESOS_PERIODO").param("periodType", "MENSUAL")
                        .param("from", today().minusMonths(3).toString()), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
    }

    @Test
    void export_requiresPermission_andIsExcelFriendlyCsv() throws Exception {
        // Caso 5: OPERADOR no exporta.
        mockMvc.perform(withToken(get("/api/v1/reports/revenue/export"), login(OPERADOR))).andExpect(status().isForbidden());

        Session finance = login(FINANZAS);
        byte[] csv = mockMvc.perform(withToken(get("/api/v1/reports/delinquent-clients/export"), finance))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("morosos-")))
                .andReturn().getResponse().getContentAsByteArray();
        String text = new String(csv, StandardCharsets.UTF_8);
        assertThat(text).startsWith("﻿").contains("Cliente;Documento;").contains("Jorge Salas");

        mockMvc.perform(withToken(get("/api/v1/reports/delinquent-clients"), finance))
                .andExpect(jsonPath("$.clients[*].clientName").value(org.hamcrest.Matchers.hasItem("Jorge Salas")))
                .andExpect(jsonPath("$.totalOverdue").isNumber());
        mockMvc.perform(withToken(get("/api/v1/reports/occupancy").param("from", today().minusDays(120).toString())
                        .param("to", today().toString()), finance))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_REPORT_RANGE"));
        mockMvc.perform(withToken(get("/api/v1/reports/unknown/export"), finance)).andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------------ auxiliares

    private static LocalDate today() {
        return LocalDate.now(LIMA);
    }

    private BigDecimal revenueThisMonth(Session session) throws Exception {
        String body = mockMvc.perform(withToken(get("/api/v1/dashboard"), session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return new BigDecimal(JsonPath.read(body, "$.revenueThisMonth").toString());
    }

    /** La invalidación ocurre después del commit, en el listener de tiempo real. */
    private void waitUntilEvicted() throws InterruptedException {
        for (int i = 0; i < 50 && Boolean.TRUE.equals(redisTemplate.hasKey(CACHE_KEY)); i++) {
            Thread.sleep(100);
        }
        assertThat(redisTemplate.hasKey(CACHE_KEY)).isFalse();
    }

    /** Factura manual sobre un contrato ACTIVO propio (no toca las facturas del seed). */
    private UUID newInvoice(Session session, BigDecimal amount) throws Exception {
        String clientEmail = registerClient().email();
        UUID contractId = transactionTemplate.execute(tx -> {
            Contract contract = new Contract();
            contract.setContractNumber("KPI-" + System.nanoTime() % 1_000_000_000L);
            contract.setClient(clientRepository.findByEmailIgnoreCase(clientEmail).orElseThrow());
            contract.setVehicle(vehicleRepository.findByPlate("QRS-321").orElseThrow());
            contract.setCreatedBy(userRepository.findByEmailIgnoreCase(OPERADOR).orElseThrow());
            contract.setStartDate(today());
            contract.setEndDate(today().plusDays(2));
            contract.setDailyRate(new BigDecimal("80.00"));
            contract.setTotalAmount(new BigDecimal("240.00"));
            contract.setStatus(ContractStatus.ACTIVO);
            return contractRepository.save(contract).getId();
        });
        String body = mockMvc.perform(withToken(post("/api/v1/invoices"), session).contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(Map.of("contractId", contractId, "items", List.of(Map.of(
                                "itemType", "OTRO", "description", "Cargo de prueba KPI", "quantity", 1,
                                "unitPriceWithTax", amount))))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.id"));
    }
}
