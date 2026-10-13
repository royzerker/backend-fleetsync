package com.fleetsync.event;

import java.util.List;
import java.util.UUID;

import com.fleetsync.dto.response.AlertResponses.NotificationMessage;

/**
 * Notificaciones IN_APP creadas en la transacción actual (PRD-09 HU-09-01). Se
 * entregan por WebSocket solo después del commit.
 */
public record NotificationsCreatedEvent(List<Delivery> deliveries) {

    public record Delivery(UUID notificationId, UUID recipientId, NotificationMessage message) {
    }
}
