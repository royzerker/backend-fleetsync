package com.fleetsync.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import com.fleetsync.entity.enums.MeasurementPeriod;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public final class SlaRequests {
    private SlaRequests() {
    }

    public record ContractSlaCreateRequest(
            @NotNull UUID slaMetricId,
            @NotNull @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal thresholdValue,
            @NotNull MeasurementPeriod measurementPeriod,
            @NotNull @PositiveOrZero @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal penaltyPct) {
    }

    public record ContractSlaUpdateRequest(
            @NotNull @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal thresholdValue,
            @NotNull MeasurementPeriod measurementPeriod,
            @NotNull @PositiveOrZero @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal penaltyPct) {
    }

    public record ContractSlaActiveRequest(@NotNull Boolean active) {
    }

    public record ComplianceRecordCreateRequest(
            @NotNull LocalDate periodStart,
            @NotNull LocalDate periodEnd,
            @NotNull @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal measuredValue,
            @Size(max = 255) String notes) {
        public ComplianceRecordCreateRequest {
            notes = notes == null || notes.isBlank() ? null : notes.trim();
        }
    }

    public record ComplianceFilter(Boolean compliant, String metricCode, UUID clientId, UUID contractId, LocalDate from,
            LocalDate to) {
    }
}
