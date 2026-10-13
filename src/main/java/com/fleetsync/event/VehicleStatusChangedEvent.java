package com.fleetsync.event;

import java.time.Instant;
import java.util.UUID;

import com.fleetsync.entity.enums.VehicleStatus;

public record VehicleStatusChangedEvent(
        UUID vehicleId,
        String plate,
        VehicleStatus previousStatus,
        VehicleStatus newStatus,
        String reason,
        Instant occurredAt) {
}
