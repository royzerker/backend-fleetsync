package com.fleetsync.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.fleetsync.entity.enums.VehicleStatus;

public record VehiclePositionUpdatedEvent(
        UUID vehicleId,
        String plate,
        BigDecimal latitude,
        BigDecimal longitude,
        BigDecimal speedKmh,
        Short headingDeg,
        VehicleStatus status,
        Instant recordedAt,
        Instant occurredAt) {
}
