package com.fleetsync.event;

import java.time.Instant;

public record DashboardKpisChangedEvent(String reason, Instant occurredAt) {
}
