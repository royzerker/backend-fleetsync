package com.fleetsync.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fleetsync.entity.enums.VehicleStatus;

/** Respuestas del monitoreo GPS y mensajes de {@code /topic/fleet.*} (PRD-04). */
public final class TrackingResponses {

    private TrackingResponses() {
    }

    /** Snapshot de un vehículo para el mapa (HU-04-03). Sin posición si nunca reportó. */
    public record VehiclePositionResponse(
            UUID vehicleId,
            String plate,
            String brandName,
            String modelName,
            UUID categoryId,
            String categoryName,
            VehicleStatus status,
            BigDecimal latitude,
            BigDecimal longitude,
            BigDecimal speedKmh,
            Short headingDeg,
            Instant recordedAt,
            UUID contractId,
            String contractNumber,
            String clientName) {
    }

    public record RoutePoint(BigDecimal latitude, BigDecimal longitude, BigDecimal speedKmh, Short headingDeg,
            Instant recordedAt) {
    }

    /** Recorrido histórico (HU-04-04). {@code sampled} indica que se redujo a 2 000 puntos. */
    public record RouteResponse(UUID vehicleId, String plate, Instant from, Instant to, long totalPoints,
            boolean sampled, List<RoutePoint> points) {
    }

    /** Payload en {@code /topic/fleet.positions} (PRD-04 §9.2). */
    public record VehiclePositionMessage(
            String type,
            UUID vehicleId,
            String plate,
            BigDecimal latitude,
            BigDecimal longitude,
            BigDecimal speedKmh,
            Short headingDeg,
            VehicleStatus status,
            Instant recordedAt,
            Instant occurredAt) {

        public static final String TYPE = "VEHICLE_POSITION";
    }

    /** Payload en {@code /topic/fleet.status} (PRD-04 §9.2). */
    public record VehicleStatusMessage(
            String type,
            UUID vehicleId,
            String plate,
            VehicleStatus previousStatus,
            VehicleStatus newStatus,
            String reason,
            Instant occurredAt) {

        public static final String TYPE = "VEHICLE_STATUS_CHANGED";
    }
}
