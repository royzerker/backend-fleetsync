package com.fleetsync.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fleetsync.entity.enums.VehicleStatus;

public final class TrackingResponses {
    private TrackingResponses() {
    }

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

    public record RouteResponse(UUID vehicleId, String plate, Instant from, Instant to, long totalPoints,
            boolean sampled, List<RoutePoint> points) {
    }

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
