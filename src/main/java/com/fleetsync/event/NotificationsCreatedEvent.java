package com.fleetsync.event;

import java.util.List;
import java.util.UUID;

import com.fleetsync.dto.response.AlertResponses.NotificationMessage;

public record NotificationsCreatedEvent(List<Delivery> deliveries) {
    public record Delivery(UUID notificationId, UUID recipientId, NotificationMessage message) {
    }
}
