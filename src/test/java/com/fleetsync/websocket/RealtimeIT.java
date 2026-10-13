package com.fleetsync.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.converter.ByteArrayMessageConverter;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import com.fleetsync.dto.request.TelemetryRequests.TelemetryReading;
import com.fleetsync.entity.enums.AlertType;
import com.fleetsync.entity.enums.VehicleStatus;
import com.fleetsync.repository.AlertNotificationRepository;
import com.fleetsync.repository.InvoiceRepository;
import com.fleetsync.repository.UserAccountRepository;
import com.fleetsync.repository.VehicleRepository;
import com.fleetsync.repository.VehicleTelemetryRepository;
import com.fleetsync.security.JwtService;
import com.fleetsync.service.AlertService;
import com.fleetsync.service.AlertService.AlertRequest;
import com.fleetsync.service.AlertService.AlertTarget;
import com.fleetsync.service.TelemetryService;
import com.fleetsync.service.VehicleStatusService;
import com.fleetsync.support.AbstractIntegrationTest;
import com.jayway.jsonpath.JsonPath;

/**
 * Canal STOMP real (PRD-09 §12 caso 5, plan etapa 6): autenticación en CONNECT,
 * permiso por destino en SUBSCRIBE, entrega por usuario y solo después del commit.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RealtimeIT extends AbstractIntegrationTest {

    private static final long WAIT_SECONDS = 5;

    @LocalServerPort
    private int port;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserAccountRepository userRepository;

    @Autowired
    private InvoiceRepository invoiceRepository;

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private AlertNotificationRepository notificationRepository;

    @Autowired
    private AlertService alertService;

    @Autowired
    private TelemetryService telemetryService;

    @Autowired
    private VehicleTelemetryRepository telemetryRepository;

    @Autowired
    private VehicleStatusService vehicleStatusService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private org.springframework.context.ApplicationEventPublisher eventPublisher;

    @Autowired
    private org.springframework.data.redis.core.StringRedisTemplate redisTemplate;

    private final WebSocketStompClient stompClient = newClient();

    @AfterEach
    void stop() {
        stompClient.stop();
    }

    @Test
    void connect_withoutToken_isRejected() {
        CompletableFuture<StompSession> future = stompClient.connectAsync(url(), new WebSocketHttpHeaders(),
                new StompHeaders(), new StompSessionHandlerAdapter() {
                });
        assertThrows(Exception.class, () -> future.get(WAIT_SECONDS, TimeUnit.SECONDS));
    }

    @Test
    void connect_withInvalidToken_isRejected() {
        assertThrows(Exception.class, () -> connect("no-es-un-jwt", new ErrorCollector()));
    }

    @Test
    void subscribe_withoutPermission_receivesError() throws Exception {
        ErrorCollector errors = new ErrorCollector();
        StompSession session = connect(tokenFor("carlos@mail.com"), errors);

        session.subscribe(RealtimeDestinations.FLEET_STATUS, new QueueHandler(new LinkedBlockingQueue<>()));

        assertThat(errors.errors.poll(WAIT_SECONDS, TimeUnit.SECONDS)).isNotNull();
    }

    @Test
    void subscribe_unknownOrForeignUserDestination_receivesError() throws Exception {
        ErrorCollector errors = new ErrorCollector();
        StompSession session = connect(tokenFor("admin@fleetsync.com"), errors);

        session.subscribe("/user/" + UUID.randomUUID() + "/queue/notifications",
                new QueueHandler(new LinkedBlockingQueue<>()));

        assertThat(errors.errors.poll(WAIT_SECONDS, TimeUnit.SECONDS)).isNotNull();
    }

    @Test
    void notification_isDeliveredOnlyToRecipients_afterCommit() throws Exception {
        BlockingQueue<String> finance = subscribeNotifications("finanzas@fleetsync.com");
        BlockingQueue<String> operator = subscribeNotifications("operador@fleetsync.com");
        UUID invoiceId = invoiceRepository.findBySeriesAndSequenceNumber("B001", 889).orElseThrow().getId();
        LocalDate trigger = LocalDate.of(2019, 1, 1).plusDays(ThreadLocalRandom.current().nextInt(0, 300));

        // Transacción revertida: no se publica nada ni quedan notificaciones (caso 5).
        transactionTemplate.executeWithoutResult(tx -> {
            alertService.raise(request(invoiceId, trigger, "Revertida"));
            tx.setRollbackOnly();
        });
        assertThat(finance.poll(1500, TimeUnit.MILLISECONDS)).isNull();

        UUID alertId = transactionTemplate.execute(tx -> alertService.raise(request(invoiceId, trigger, "Confirmada")).orElseThrow());

        String message = finance.poll(WAIT_SECONDS, TimeUnit.SECONDS);
        assertThat(message).isNotNull();
        assertThat((String) JsonPath.read(message, "$.type")).isEqualTo("NOTIFICATION");
        assertThat((String) JsonPath.read(message, "$.alertId")).isEqualTo(alertId.toString());
        assertThat((String) JsonPath.read(message, "$.title")).isEqualTo("Confirmada");
        assertThat((String) JsonPath.read(message, "$.link.entity")).isEqualTo("invoice");
        assertThat(operator.poll(1, TimeUnit.SECONDS)).isNull();

        // Tras publicarla queda ENVIADA (HU-09-01).
        Thread.sleep(300);
        transactionTemplate.executeWithoutResult(tx -> assertThat(notificationRepository.findAll().stream()
                .filter(n -> n.getAlert().getId().equals(alertId))
                .allMatch(n -> n.getSentAt() != null && n.getDeliveryStatus().name().equals("ENVIADA"))).isTrue());
    }

    @Test
    void vehicleStatusChange_isBroadcastToFleetStatus() throws Exception {
        BlockingQueue<String> messages = new LinkedBlockingQueue<>();
        StompSession session = connect(tokenFor("operador@fleetsync.com"), new ErrorCollector());
        session.subscribe(RealtimeDestinations.FLEET_STATUS, new QueueHandler(messages));
        Thread.sleep(500);

        transactionTemplate.executeWithoutResult(tx -> {
            var vehicle = vehicleRepository.findByPlate("QRS-321").orElseThrow();
            VehicleStatus target = vehicle.getStatus() == VehicleStatus.MANTENIMIENTO
                    ? VehicleStatus.DISPONIBLE : VehicleStatus.MANTENIMIENTO;
            vehicleStatusService.changeStatus(vehicle, target, "Prueba de tiempo real", null);
        });

        String message = messages.poll(WAIT_SECONDS, TimeUnit.SECONDS);
        assertThat(message).isNotNull();
        assertThat((String) JsonPath.read(message, "$.type")).isEqualTo("VEHICLE_STATUS_CHANGED");
        assertThat((String) JsonPath.read(message, "$.plate")).isEqualTo("QRS-321");
    }

    /** PRD-10 caso 2: un cambio de KPIs invalida la caché y avisa KPIS_CHANGED tras el commit. */
    @Test
    void kpisChanged_evictsDashboardCache_andIsBroadcast() throws Exception {
        BlockingQueue<String> messages = new LinkedBlockingQueue<>();
        StompSession session = connect(tokenFor("finanzas@fleetsync.com"), new ErrorCollector());
        session.subscribe(RealtimeDestinations.DASHBOARD_KPIS, new QueueHandler(messages));
        Thread.sleep(500);
        redisTemplate.opsForValue().set("fleetsync:kpi:dashboard", "{}");

        transactionTemplate.executeWithoutResult(tx -> eventPublisher.publishEvent(
                new com.fleetsync.event.DashboardKpisChangedEvent("PAYMENT_REGISTERED", java.time.Instant.now())));

        String message = messages.poll(WAIT_SECONDS, TimeUnit.SECONDS);
        assertThat(message).isNotNull();
        assertThat((String) JsonPath.read(message, "$.type")).isEqualTo("KPIS_CHANGED");
        assertThat((String) JsonPath.read(message, "$.reason")).isEqualTo("PAYMENT_REGISTERED");
        assertThat(redisTemplate.hasKey("fleetsync:kpi:dashboard")).isFalse();
    }

    @Test
    void positions_areThrottledToOnePerSecond_butAllReadingsAreStored() throws Exception {
        BlockingQueue<String> messages = new LinkedBlockingQueue<>();
        StompSession session = connect(tokenFor("operador@fleetsync.com"), new ErrorCollector());
        session.subscribe(RealtimeDestinations.FLEET_POSITIONS, new QueueHandler(messages));
        Thread.sleep(500);
        String gps = transactionTemplate.execute(tx -> {
            var vehicle = vehicleRepository.findByPlate("XYZ-789").orElseThrow();
            vehicle.setGpsDeviceId("RT-XYZ-789");
            return vehicle.getGpsDeviceId();
        });
        UUID vehicleId = vehicleRepository.findByPlate("XYZ-789").orElseThrow().getId();
        long before = telemetryRepository.countByVehicleIdAndRecordedAtBetween(vehicleId, Instant.EPOCH, Instant.now().plusSeconds(3600));

        // Caso 7: 5 lecturas del mismo vehículo en menos de 1 s → 5 filas, 1 evento.
        Instant base = Instant.now();
        for (int i = 0; i < 5; i++) {
            telemetryService.ingest(new TelemetryReading(gps, new BigDecimal("-12.12" + i), new BigDecimal("-77.03"),
                    BigDecimal.TEN, (short) 90, null, null, true, base.plusMillis(i * 10L)));
        }

        String first = messages.poll(WAIT_SECONDS, TimeUnit.SECONDS);
        assertThat(first).isNotNull();
        assertThat((String) JsonPath.read(first, "$.type")).isEqualTo("VEHICLE_POSITION");
        assertThat((String) JsonPath.read(first, "$.plate")).isEqualTo("XYZ-789");
        assertThat(messages.poll(1500, TimeUnit.MILLISECONDS)).isNull();
        assertThat(telemetryRepository.countByVehicleIdAndRecordedAtBetween(vehicleId, Instant.EPOCH,
                Instant.now().plusSeconds(3600))).isEqualTo(before + 5);
    }

    @Test
    void subscribeFleetPositions_asFinance_receivesError() throws Exception {
        ErrorCollector errors = new ErrorCollector();
        StompSession session = connect(tokenFor("finanzas@fleetsync.com"), errors);
        session.subscribe(RealtimeDestinations.FLEET_POSITIONS, new QueueHandler(new LinkedBlockingQueue<>()));
        assertThat(errors.errors.poll(WAIT_SECONDS, TimeUnit.SECONDS)).isNotNull();
    }

    // ------------------------------------------------------------------ auxiliares

    private static AlertRequest request(UUID invoiceId, LocalDate trigger, String title) {
        return new AlertRequest(AlertType.FACTURA_VENCIDA, null, title, "Mensaje", AlertTarget.invoice(invoiceId), trigger);
    }

    private BlockingQueue<String> subscribeNotifications(String email) throws Exception {
        BlockingQueue<String> messages = new LinkedBlockingQueue<>();
        StompSession session = connect(tokenFor(email), new ErrorCollector());
        session.subscribe(RealtimeDestinations.USER_NOTIFICATIONS, new QueueHandler(messages));
        Thread.sleep(500);
        return messages;
    }

    private StompSession connect(String token, ErrorCollector handler) throws Exception {
        StompHeaders connectHeaders = new StompHeaders();
        connectHeaders.add("Authorization", "Bearer " + token);
        return stompClient.connectAsync(url(), new WebSocketHttpHeaders(), connectHeaders, handler)
                .get(WAIT_SECONDS, TimeUnit.SECONDS);
    }

    private String tokenFor(String email) {
        return transactionTemplate.execute(tx ->
                jwtService.issueAccessToken(userRepository.findWithRoleByEmailIgnoreCase(email).orElseThrow()).value());
    }

    private String url() {
        return "ws://localhost:" + port + "/ws";
    }

    private static WebSocketStompClient newClient() {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new ByteArrayMessageConverter());
        return client;
    }

    /** Guarda los cuerpos recibidos como texto JSON. */
    private record QueueHandler(BlockingQueue<String> messages) implements StompFrameHandler {

        @Override
        public Type getPayloadType(StompHeaders headers) {
            return byte[].class;
        }

        @Override
        public void handleFrame(StompHeaders headers, Object payload) {
            messages.add(new String((byte[]) payload, StandardCharsets.UTF_8));
        }
    }

    /** Registra frames ERROR y caídas de conexión. */
    private static final class ErrorCollector extends StompSessionHandlerAdapter {

        private final BlockingQueue<String> errors = new LinkedBlockingQueue<>();

        @Override
        public Type getPayloadType(StompHeaders headers) {
            return byte[].class;
        }

        @Override
        public void handleFrame(StompHeaders headers, Object payload) {
            errors.add("ERROR " + headers.getFirst("message"));
        }

        @Override
        public void handleException(StompSession session, StompCommand command, StompHeaders headers, byte[] payload,
                Throwable exception) {
            errors.add("EXCEPTION " + exception.getMessage());
        }

        @Override
        public void handleTransportError(StompSession session, Throwable exception) {
            errors.add("TRANSPORT " + exception.getMessage());
        }
    }
}
