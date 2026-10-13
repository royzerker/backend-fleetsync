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

/** Requests de SLA (PRD-07). */
public final class SlaRequests {

    private SlaRequests() {
    }

    /** Agregar un SLA al contrato (HU-07-02). El rango del umbral depende de la unidad (RN-07-03). */
    public record ContractSlaCreateRequest(
            @NotNull UUID slaMetricId,
            @NotNull @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal thresholdValue,
            @NotNull MeasurementPeriod measurementPeriod,
            @NotNull @PositiveOrZero @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal penaltyPct) {
    }

    /** Editar umbral, periodo y penalidad; solo si el SLA aún no tiene mediciones. */
    public record ContractSlaUpdateRequest(
            @NotNull @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal thresholdValue,
            @NotNull MeasurementPeriod measurementPeriod,
            @NotNull @PositiveOrZero @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal penaltyPct) {
    }

    public record ContractSlaActiveRequest(@NotNull Boolean active) {
    }

    /** Medición manual (HU-07-04); {@code compliant} lo calcula el service (RN-07-02). */
    public record ComplianceRecordCreateRequest(
            @NotNull LocalDate periodStart,
            @NotNull LocalDate periodEnd,
            @NotNull @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal measuredValue,
            @Size(max = 255) String notes) {

        public ComplianceRecordCreateRequest {
            notes = notes == null || notes.isBlank() ? null : notes.trim();
        }
    }

    /** Filtros de la vista global (HU-07-06); {@code from}/{@code to} sobre el fin del periodo medido. */
    public record ComplianceFilter(Boolean compliant, String metricCode, UUID clientId, UUID contractId, LocalDate from,
            LocalDate to) {
    }
}
