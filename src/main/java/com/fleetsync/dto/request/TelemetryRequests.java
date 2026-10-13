package com.fleetsync.dto.request;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fleetsync.entity.enums.VehicleStatus;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public final class TelemetryRequests {
    private TelemetryRequests() {
    }

    public record TelemetryReading(
            @NotBlank @Size(max = 50) String gpsDeviceId,
            @NotNull @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
            @NotNull @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
            @PositiveOrZero BigDecimal speedKmh,
            @Min(0) @Max(359) Short headingDeg,
            @PositiveOrZero Integer odometerKm,
            @Min(0) @Max(100) Short fuelLevelPct,
            Boolean engineOn,
            @NotNull Instant recordedAt) {
        public TelemetryReading {
            gpsDeviceId = gpsDeviceId == null ? null : gpsDeviceId.trim();
        }
    }

    public record TelemetryBatchRequest(@NotEmpty @Size(max = 100) List<@Valid @NotNull TelemetryReading> readings) {
    }

    public record PositionFilter(VehicleStatus status, UUID categoryId) {
    }
}
