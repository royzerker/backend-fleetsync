package com.fleetsync.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.fleetsync.entity.enums.AlertSeverity;
import com.fleetsync.entity.enums.AlertStatus;
import com.fleetsync.entity.enums.AlertType;

public final class AlertResponses {
    private AlertResponses() {
    }

    public record AlertLink(String entity, UUID id) {
    }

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
