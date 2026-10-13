package com.fleetsync.websocket;

import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.fleetsync.dto.response.TrackingResponses.VehiclePositionMessage;
import com.fleetsync.dto.response.TrackingResponses.VehicleStatusMessage;
import com.fleetsync.event.DashboardKpisChangedEvent;
import com.fleetsync.event.NotificationsCreatedEvent;
import com.fleetsync.event.NotificationsCreatedEvent.Delivery;
import com.fleetsync.event.VehiclePositionUpdatedEvent;
import com.fleetsync.event.VehicleStatusChangedEvent;
import com.fleetsync.service.DashboardService;
import com.fleetsync.service.UserNotificationService;
import com.fleetsync.service.cache.PositionCacheService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Reenvía los eventos de dominio al canal en tiempo real **después del commit**
 * (CLAUDE.md §8.3): si la transacción se revierte, nada se publica.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RealtimeEventListener {

    private final RealtimePublisher publisher;
    private final UserNotificationService notificationService;
    private final PositionCacheService positionCache;
    private final DashboardService dashboardService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onVehicleStatusChanged(VehicleStatusChangedEvent event) {
        publisher.toTopic(RealtimeDestinations.FLEET_STATUS, new VehicleStatusMessage(VehicleStatusMessage.TYPE,
                event.vehicleId(), event.plate(), event.previousStatus(), event.newStatus(), event.reason(),
                event.occurredAt()));
        // La ocupación y la flota por estado cambian con cada estado de vehículo (PRD-10 HU-10-02).
        notifyKpisChanged("VEHICLE_STATUS_CHANGED", event.occurredAt());
    }

    /** Siempre actualiza la caché; difunde como máximo 1 posición por segundo por vehículo (RN-04-04). */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onVehiclePositionUpdated(VehiclePositionUpdatedEvent event) {
        positionCache.save(event);
        if (positionCache.tryAcquireBroadcast(event.vehicleId())) {
            publisher.toTopic(RealtimeDestinations.FLEET_POSITIONS, new VehiclePositionMessage(
                    VehiclePositionMessage.TYPE, event.vehicleId(), event.plate(), event.latitude(),
                    event.longitude(), event.speedKmh(), event.headingDeg(), event.status(), event.recordedAt(),
                    event.occurredAt()));
        }
    }

    /** Aviso liviano: el dashboard vuelve a pedir sus KPIs por REST. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onDashboardKpisChanged(DashboardKpisChangedEvent event) {
        notifyKpisChanged(event.reason(), event.occurredAt());
    }

    /** Primero invalida la caché para que la recarga del cliente lea datos frescos. */
    private void notifyKpisChanged(String reason, java.time.Instant occurredAt) {
        dashboardService.invalidate();
        publisher.toTopic(RealtimeDestinations.DASHBOARD_KPIS,
                Map.of("type", "KPIS_CHANGED", "reason", reason, "occurredAt", occurredAt));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onNotificationsCreated(NotificationsCreatedEvent event) {
        for (Delivery delivery : event.deliveries()) {
            publisher.toUser(delivery.recipientId(), RealtimeDestinations.NOTIFICATIONS, delivery.message());
        }
        try {
            notificationService.markSent(event.deliveries().stream().map(Delivery::notificationId).toList());
        } catch (RuntimeException ex) {
            // Ya se entregaron; solo queda pendiente el registro de envío.
            log.warn("No se pudo marcar como enviadas {} notificaciones", event.deliveries().size(), ex);
        }
    }
}
