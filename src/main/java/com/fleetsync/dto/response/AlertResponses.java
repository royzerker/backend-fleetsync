package com.fleetsync.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.fleetsync.entity.enums.AlertSeverity;
import com.fleetsync.entity.enums.AlertStatus;
import com.fleetsync.entity.enums.AlertType;

/** Respuestas de alertas, notificaciones IN_APP y mensajes en tiempo real (PRD-09). */
public final class AlertResponses {

    private AlertResponses() {
    }

    /** Entidad principal referenciada (RN-09-05): {@code vehicle}, {@code contract}, {@code invoice}, {@code maintenance} o {@code sla}. */
    public record AlertLink(String entity, UUID id) {
    }

    /** Bandeja operativa (HU-09-03). */
    public record AlertResponse(
            UUID id,
            AlertType alertType,
            AlertSeverity severity,
            String title,
            String message,
            AlertLink link,
            LocalDate triggerDate,
            AlertStatus status,
            String resolvedByName,
            Instant resolvedAt,
            Instant createdAt) {
    }

    /** Notificación del usuario autenticado (HU-09-02). */
    public record NotificationResponse(
            UUID id,
            UUID alertId,
            AlertType alertType,
            AlertSeverity severity,
            String title,
            String message,
            AlertLink link,
            Instant createdAt,
            Instant readAt) {
    }

    public record UnreadCountResponse(long count) {
    }

    /** Payload en {@code /user/queue/notifications} (PRD-09 §10). */
    public record NotificationMessage(
            String type,
            UUID notificationId,
            UUID alertId,
            AlertType alertType,
            AlertSeverity severity,
            String title,
            String message,
            AlertLink link,
            Instant occurredAt) {

        public static final String TYPE = "NOTIFICATION";
    }
}
