package com.fleetsync.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.fleetsync.entity.enums.MaintenanceStatus;
import com.fleetsync.entity.enums.MaintenanceType;
import com.fleetsync.entity.enums.VehicleStatus;

/** Respuestas de mantenimiento (PRD-05). */
public final class MaintenanceResponses {

    private MaintenanceResponses() {
    }

    public record MaintenanceResponse(
            UUID id,
            UUID vehicleId,
            String plate,
            String vehicleName,
            VehicleStatus vehicleStatus,
            MaintenanceType maintenanceType,
            MaintenanceStatus status,
            LocalDate scheduledDate,
            Instant startedAt,
            Instant completedAt,
            Integer mileageKm,
            Integer nextServiceKm,
            String workshopName,
            BigDecimal cost,
            String description,
            String createdByName,
            Instant createdAt) {
    }

    /** Historial del vehículo con costo acumulado (HU-05-05). */
    public record VehicleMaintenanceHistory(UUID vehicleId, BigDecimal totalCost, long completedCount,
            List<MaintenanceResponse> records) {
    }
}
