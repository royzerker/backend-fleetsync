package com.fleetsync.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.fleetsync.entity.enums.ComparisonOperator;
import com.fleetsync.entity.enums.MeasurementPeriod;

public final class SlaResponses {
    private SlaResponses() {
    }

    public enum PenaltyStatus {
        NO_APLICA,
        PENDIENTE,
        APLICADA
    }

    public record SlaMetricResponse(UUID id, String code, String name, String description, String unit,
            ComparisonOperator comparisonOperator, String operatorSymbol, boolean automatic) {
    }

    public record ContractSlaResponse(
            UUID id,
            UUID contractId,
            SlaMetricResponse metric,
            BigDecimal thresholdValue,
            MeasurementPeriod measurementPeriod,
            BigDecimal penaltyPct,
            boolean active,
            long measurementCount,
            long compliantCount,
            ComplianceRecordResponse lastMeasurement,
            Instant createdAt) {
    }

    public record ComplianceRecordResponse(
            UUID id,
            UUID contractSlaId,
            UUID contractId,
            String contractNumber,
            UUID clientId,
            String clientName,
            String vehiclePlate,
            String metricCode,
            String metricName,
            String unit,
            String operatorSymbol,
            BigDecimal thresholdValue,
            LocalDate periodStart,
            LocalDate periodEnd,
            BigDecimal measuredValue,
            boolean compliant,
            String notes,
            boolean manual,
            Instant measuredAt,
            BigDecimal penaltyAmount,
            PenaltyStatus penaltyStatus,
            UUID penaltyInvoiceId,
            String penaltyInvoiceNumber) {
    }

    public record ComplianceSummaryResponse(long total, long compliant, long nonCompliant, BigDecimal complianceRate,
            BigDecimal pendingPenalties, BigDecimal appliedPenalties) {
    }
}
