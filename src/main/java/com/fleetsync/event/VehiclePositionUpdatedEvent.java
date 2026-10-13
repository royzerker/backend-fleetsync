package com.fleetsync.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.fleetsync.entity.enums.VehicleStatus;

/**
 * Nueva última posición de un vehículo (PRD-04 HU-04-02). Solo se publica si la
 * lectura es más reciente que la anterior; después del commit se guarda en Redis
 * y se difunde en {@code /topic/fleet.positions}.
 */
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
