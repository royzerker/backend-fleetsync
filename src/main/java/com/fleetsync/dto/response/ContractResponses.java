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

/** Respuestas de contratos (PRD-06). */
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

    /** Fila de la tabla de alquileres (Fig. 17). {@code approved} distingue "En revisión" de "Por recoger". */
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

    /** Detalle (HU-06-08) y modal del cliente (HU-06-09). */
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

    /** Cargo calculado para la devolución (vista previa antes de confirmar). */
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

    /** Inicio del cliente (Fig. 9, HU-06-10). */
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
