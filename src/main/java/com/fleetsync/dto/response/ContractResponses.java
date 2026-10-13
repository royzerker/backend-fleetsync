package com.fleetsync.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.fleetsync.entity.enums.BillingFrequency;
import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.entity.enums.InspectionType;
import com.fleetsync.entity.enums.InvoiceItemType;

public final class ContractResponses {
    private ContractResponses() {
    }

    public record ContractQuoteResponse(
            UUID vehicleId,
            LocalDate startDate,
            LocalDate endDate,
            long days,
            BigDecimal dailyRate,
            BigDecimal totalAmount,
            BillingFrequency billingFrequency) {
    }

    public record ContractSummaryResponse(
            UUID id,
            String contractNumber,
            UUID vehicleId,
            String vehicleName,
            String plate,
            UUID clientId,
            String clientName,
            LocalDate startDate,
            LocalDate endDate,
            ContractStatus status,
            boolean approved,
            BigDecimal totalAmount,
            BigDecimal balanceDue) {
    }

    public record InspectionResponse(
            UUID id,
            InspectionType inspectionType,
            Integer mileageKm,
            Short fuelLevelPct,
            String exteriorCondition,
            String interiorCondition,
            boolean damagesFound,
            String damagesDescription,
            String inspectedByName,
            Instant inspectedAt) {
    }

    public record ContractResponse(
            UUID id,
            String contractNumber,
            ContractStatus status,
            boolean approved,
            UUID clientId,
            String clientName,
            String clientDocument,
            UUID vehicleId,
            String vehicleName,
            String plate,
            LocalDate startDate,
            LocalDate endDate,
            LocalDate actualReturnDate,
            long days,
            Long daysRemaining,
            BigDecimal dailyRate,
            BigDecimal totalAmount,
            BigDecimal depositAmount,
            BillingFrequency billingFrequency,
            Integer mileageLimitKm,
            BigDecimal extraKmRate,
            String createdByName,
            String approvedByName,
            Instant approvedAt,
            String cancellationReason,
            Instant cancelledAt,
            String notes,
            BigDecimal invoicedAmount,
            BigDecimal balanceDue,
            List<InspectionResponse> inspections,
            Integer version,
            Instant createdAt) {
    }

    public record ChargeLine(InvoiceItemType type, String description, BigDecimal quantity, BigDecimal unitPrice,
            BigDecimal amount) {
    }

    public record ReturnPreviewResponse(
            long kmDriven,
            Integer mileageLimitKm,
            long lateDays,
            List<ChargeLine> charges,
            BigDecimal totalCharges) {
    }

    public record ClientDashboardResponse(
            int activeVehicles,
            int openContracts,
            int pendingRequests,
            NextPayment nextPayment,
            List<ContractSummaryResponse> currentContracts) {
    }

    public record NextPayment(UUID invoiceId, String invoiceNumber, BigDecimal balanceDue, LocalDate dueDate,
            boolean overdue) {
    }
}
