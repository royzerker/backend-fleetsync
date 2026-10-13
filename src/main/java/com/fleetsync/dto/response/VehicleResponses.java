package com.fleetsync.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.fleetsync.entity.enums.FuelType;
import com.fleetsync.entity.enums.Transmission;
import com.fleetsync.entity.enums.VehicleStatus;

/** Respuestas del módulo de vehículos (PRD-03). */
public final class VehicleResponses {

    private VehicleResponses() {
    }

    /** Estado de los documentos (SOAT, revisión técnica, seguro) respecto a hoy. */
    public enum DocumentAlert {
        OK, EXPIRING, EXPIRED
    }

    /** Fila del listado interno (HU-03-07). */
    public record VehicleSummaryResponse(
            UUID id,
            String plate,
            String brandName,
            String modelName,
            Short manufactureYear,
            String categoryName,
            VehicleStatus status,
            BigDecimal dailyRate,
            Integer mileageKm,
            boolean active,
            LocalDate nextDocumentExpiry,
            DocumentAlert documentAlert,
            String primaryImageUrl) {
    }

    /** Detalle completo del vehículo (vista interna). */
    public record VehicleResponse(
            UUID id,
            String plate,
            String vin,
            UUID brandId,
            String brandName,
            UUID modelId,
            String modelName,
            UUID categoryId,
            String categoryName,
            Short manufactureYear,
            String color,
            FuelType fuelType,
            Transmission transmission,
            Short seats,
            Integer mileageKm,
            BigDecimal dailyRate,
            VehicleStatus status,
            String gpsDeviceId,
            BigDecimal currentLatitude,
            BigDecimal currentLongitude,
            Instant lastLocationAt,
            String insurancePolicy,
            LocalDate insuranceExpiry,
            LocalDate technicalReviewExpiry,
            LocalDate soatExpiry,
            DocumentAlert documentAlert,
            boolean active,
            Integer version,
            Instant createdAt,
            Instant updatedAt,
            List<VehicleImageResponse> images) {
    }

    public record VehicleImageResponse(UUID id, String url, boolean primary, Short sortOrder) {
    }

    /** Línea de la bitácora de estados (HU-03-06). {@code changedBy} null = sistema. */
    public record VehicleStatusHistoryResponse(
            UUID id,
            VehicleStatus previousStatus,
            VehicleStatus newStatus,
            String reason,
            String changedBy,
            Instant changedAt) {
    }

    /** Tarjeta del catálogo de alquiler (HU-03-09): sin placa, VIN, GPS, ubicación ni seguros. */
    public record RentalCatalogItemResponse(
            UUID id,
            String brandName,
            String modelName,
            Short manufactureYear,
            String categoryCode,
            String categoryName,
            Transmission transmission,
            FuelType fuelType,
            Short seats,
            BigDecimal dailyRate,
            String primaryImageUrl) {
    }

    public record RentalCatalogDetailResponse(
            UUID id,
            String brandName,
            String modelName,
            Short manufactureYear,
            String categoryCode,
            String categoryName,
            Transmission transmission,
            FuelType fuelType,
            Short seats,
            String color,
            BigDecimal dailyRate,
            List<VehicleImageResponse> images) {
    }
}
