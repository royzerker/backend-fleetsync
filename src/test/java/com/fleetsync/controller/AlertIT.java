package com.fleetsync.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.transaction.support.TransactionTemplate;

import com.fleetsync.entity.Alert;
import com.fleetsync.entity.AlertNotification;
import com.fleetsync.entity.enums.AlertStatus;
import com.fleetsync.entity.enums.AlertType;
import com.fleetsync.repository.AlertNotificationRepository;
import com.fleetsync.repository.AlertRepository;
import com.fleetsync.repository.ContractRepository;
import com.fleetsync.repository.InvoiceRepository;
import com.fleetsync.service.AlertService;
import com.fleetsync.service.AlertService.AlertRequest;
import com.fleetsync.service.AlertService.AlertTarget;
import com.fleetsync.support.AbstractWebIntegrationTest;
import com.jayway.jsonpath.JsonPath;

/** PRD-09 §12 (casos 1, 2, 3, 4 y 6) + bandeja, notificaciones y jobs manuales. */
class AlertIT extends AbstractWebIntegrationTest {

    @Autowired
    private AlertService alertService;

    @Autowired
    private AlertRepository alertRepository;

    @Autowired
    private AlertNotificationRepository notificationRepository;

    @Autowired
    private InvoiceRepository invoiceRepository;

    @Autowired
    private ContractRepository contractRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    // ------------------------------------------------------------------ generación (casos 1 y 2)

    @Test
    void raise_sameCauseTwice_createsOneAlertRoutedByRole() {
        UUID invoiceId = invoiceId(889);
        LocalDate trigger = randomDate();

        UUID alertId = raise(AlertType.FACTURA_VENCIDA, AlertTarget.invoice(invoiceId), trigger);
        UUID duplicate = raise(AlertType.FACTURA_VENCIDA, AlertTarget.invoice(invoiceId), trigger);

        assertThat(alertId).isNotNull();
        assertThat(duplicate).isNull();
        List<String> recipients = recipientEmails(alertId);
        // Factura de Carlos Ramírez (cliente con cuenta): ADMIN, FINANZAS y el cliente dueño; no OPERADOR.
        assertThat(recipients).containsExactlyInAnyOrder(ADMIN, FINANZAS, CLIENTE);
    }

    @Test
    void raise_withoutSeverity_usesTypeDefault() {
        UUID alertId = raise(AlertType.FACTURA_POR_VENCER, AlertTarget.invoice(invoiceId(889)), randomDate());
        transactionTemplate.executeWithoutResult(tx ->
                assertThat(alertRepository.findById(alertId).orElseThrow().getSeverity().name()).isEqualTo("BAJA"));
        assertThat(recipientEmails(alertId)).containsExactlyInAnyOrder(FINANZAS, CLIENTE);
    }

    // ------------------------------------------------------------------ autorresolución (caso 3)

    @Test
    void resolveAutomatically_closesOpenAlertsOfTheEntity() {
        UUID invoiceId = invoiceId(889);
        UUID alertId = raise(AlertType.FACTURA_VENCIDA, AlertTarget.invoice(invoiceId), randomDate());

        Integer resolved = transactionTemplate.execute(tx -> alertService.resolveAutomatically(
                Set.of(AlertType.FACTURA_VENCIDA, AlertType.FACTURA_POR_VENCER), AlertTarget.invoice(invoiceId)));

        assertThat(resolved).isGreaterThanOrEqualTo(1);
        transactionTemplate.executeWithoutResult(tx -> {
            Alert alert = alertRepository.findById(alertId).orElseThrow();
            assertThat(alert.getStatus()).isEqualTo(AlertStatus.RESUELTA);
            assertThat(alert.getResolvedBy()).isNull();
            assertThat(alert.getResolvedAt()).isNotNull();
        });
    }

    @Test
    void clientReadingRequestAnswer_resolvesTheAlert() throws Exception {
        UUID contractId = contractRepository.findByContractNumber("CTR-2026-001042").orElseThrow().getId();
        UUID alertId = raise(AlertType.SOLICITUD_APROBADA, AlertTarget.contract(contractId), randomDate());
        Session client = login(CLIENTE);

        mockMvc.perform(withToken(post("/api/v1/me/notifications/{id}/read", notificationOf(alertId, CLIENTE)), client))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readAt").isNotEmpty());

        transactionTemplate.executeWithoutResult(tx ->
                assertThat(alertRepository.findById(alertId).orElseThrow().getStatus()).isEqualTo(AlertStatus.RESUELTA));
    }

    // ------------------------------------------------------------------ notificaciones (casos 4 y 6)

    @Test
    void notifications_ownOnly_andCountersUpdate() throws Exception {
        UUID alertId = raise(AlertType.FACTURA_VENCIDA, AlertTarget.invoice(invoiceId(889)), randomDate());
        Session finance = login(FINANZAS);
        Session admin = login(ADMIN);
        UUID financeNotification = notificationOf(alertId, FINANZAS);

        mockMvc.perform(withToken(post("/api/v1/me/notifications/{id}/read", financeNotification), admin))
                .andExpect(status().isNotFound());

        long before = unreadCount(finance);
        mockMvc.perform(withToken(get("/api/v1/me/notifications").param("unreadOnly", "true"), finance))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", hasItem(financeNotification.toString())))
                .andExpect(jsonPath("$.content[0].link.entity").value("invoice"));
        mockMvc.perform(withToken(post("/api/v1/me/notifications/{id}/read", financeNotification), finance))
                .andExpect(status().isOk());
        assertThat(unreadCount(finance)).isEqualTo(before - 1);

        mockMvc.perform(withToken(post("/api/v1/me/notifications/read-all"), finance)).andExpect(status().isOk());
        assertThat(unreadCount(finance)).isZero();
    }

    @Test
    void permissions_clienteCannotSeeAlertsButSeesOwnNotifications() throws Exception {
        Session client = login(CLIENTE);
        mockMvc.perform(withToken(get("/api/v1/alerts"), client)).andExpect(status().isForbidden());
        mockMvc.perform(withToken(get("/api/v1/me/notifications"), client)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/me/notifications/unread-count")).andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ bandeja (HU-09-03)

    @Test
    void inbox_readResolveAndDismissFollowTransitions() throws Exception {
        Session operator = login(OPERADOR);
        LocalDate trigger = randomDate();
        UUID first = raise(AlertType.FACTURA_VENCIDA, AlertTarget.invoice(invoiceId(889)), trigger);
        UUID second = raise(AlertType.FACTURA_POR_VENCER, AlertTarget.invoice(invoiceId(889)), trigger);

        mockMvc.perform(withToken(get("/api/v1/alerts").param("type", "FACTURA_VENCIDA")
                        .param("from", trigger.toString()).param("to", trigger.toString()), operator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(first.toString()))
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(withToken(post("/api/v1/alerts/{id}/read", first), operator))
                .andExpect(jsonPath("$.status").value("LEIDA"));
        mockMvc.perform(withToken(post("/api/v1/alerts/{id}/resolve", first), operator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESUELTA"))
                .andExpect(jsonPath("$.resolvedByName").isNotEmpty());
        mockMvc.perform(withToken(post("/api/v1/alerts/{id}/resolve", first), operator))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));

        mockMvc.perform(withToken(post("/api/v1/alerts/{id}/dismiss", second), operator)
                        .contentType(MediaType.APPLICATION_JSON).content(json("reason", " ")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(withToken(post("/api/v1/alerts/{id}/dismiss", second), operator)
                        .contentType(MediaType.APPLICATION_JSON).content(json("reason", "Pago confirmado por teléfono")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DESCARTADA"));
    }

    @Test
    void seededOverdueInvoiceAlert_isVisibleInInbox() throws Exception {
        mockMvc.perform(withToken(get("/api/v1/alerts").param("type", "FACTURA_VENCIDA")
                        .param("from", "2026-07-10").param("to", "2026-07-10"), login(FINANZAS)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Factura B001-00000870 vencida"));
    }

    // ------------------------------------------------------------------ jobs manuales (PRD-09 §7)

    @Test
    void manualJobs_onlyAdministrator() throws Exception {
        mockMvc.perform(withToken(post("/api/v1/admin/jobs/token-cleanup/run"), login(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true));
        mockMvc.perform(withToken(post("/api/v1/admin/jobs/no-existe/run"), login(ADMIN)))
                .andExpect(status().isNotFound());
        mockMvc.perform(withToken(post("/api/v1/admin/jobs/token-cleanup/run"), login(OPERADOR)))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------ auxiliares

    private UUID raise(AlertType type, AlertTarget target, LocalDate trigger) {
        return transactionTemplate.execute(tx -> alertService.raise(new AlertRequest(type, null,
                "Alerta de prueba " + type, "Mensaje de prueba", target, trigger)).orElse(null));
    }

    private UUID invoiceId(int sequence) {
        return invoiceRepository.findBySeriesAndSequenceNumber("B001", sequence).orElseThrow().getId();
    }

    private List<String> recipientEmails(UUID alertId) {
        return transactionTemplate.execute(tx -> notificationRepository.findAll().stream()
                .filter(n -> n.getAlert().getId().equals(alertId))
                .map(n -> n.getRecipient().getEmail())
                .toList());
    }

    private UUID notificationOf(UUID alertId, String email) {
        return transactionTemplate.execute(tx -> notificationRepository.findAll().stream()
                .filter(n -> n.getAlert().getId().equals(alertId) && n.getRecipient().getEmail().equals(email))
                .map(AlertNotification::getId)
                .findFirst().orElseThrow());
    }

    private long unreadCount(Session session) throws Exception {
        String body = mockMvc.perform(withToken(get("/api/v1/me/notifications/unread-count"), session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.count")).longValue();
    }

    /** Fecha única por prueba para no chocar con la idempotencia de otras pruebas. */
    private static LocalDate randomDate() {
        return LocalDate.of(2020, 1, 1).plusDays(ThreadLocalRandom.current().nextInt(0, 3000));
    }
}
