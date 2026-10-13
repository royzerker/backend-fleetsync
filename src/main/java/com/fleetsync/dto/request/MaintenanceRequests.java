package com.fleetsync.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import com.fleetsync.entity.enums.MaintenanceStatus;
import com.fleetsync.entity.enums.MaintenanceType;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public final class MaintenanceRequests {
    private MaintenanceRequests() {
    }

    public record MaintenanceSaveRequest(
            @NotNull UUID vehicleId,
            @NotNull MaintenanceType maintenanceType,
            @NotNull LocalDate scheduledDate,
            @Size(max = 150) String workshopName,
            @Size(max = 500) String description,
            @Positive Integer nextServiceKm,
            Boolean confirmOverlap) {
        public boolean overlapConfirmed() {
            return Boolean.TRUE.equals(confirmOverlap);
        }
    }

    public record MaintenanceStartRequest(@PositiveOrZero Integer mileageKm) {
    }

    public record MaintenanceCompleteRequest(
            @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal cost,
            @PositiveOrZero Integer mileageKm,
            @Positive Integer nextServiceKm,
            @Size(max = 500) String notes,
            Boolean outOfService,
            @Size(max = 255) String outOfServiceReason) {
        public boolean leaveOutOfService() {
            return Boolean.TRUE.equals(outOfService);
        }
    }

    public record MaintenanceCancelRequest(@NotBlank @Size(max = 200) String reason) {
        public MaintenanceCancelRequest {
            reason = reason == null ? null : reason.trim();
        }
    }

    public record MaintenanceFilter(UUID vehicleId, MaintenanceStatus status, MaintenanceType type, LocalDate from,
            LocalDate to) {
    }
}
