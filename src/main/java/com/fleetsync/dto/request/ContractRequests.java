package com.fleetsync.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import com.fleetsync.entity.enums.BillingFrequency;
import com.fleetsync.entity.enums.ContractStatus;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public final class ContractRequests {
    private ContractRequests() {
    }

    public record ContractQuoteRequest(@NotNull UUID vehicleId, @NotNull LocalDate startDate, @NotNull LocalDate endDate) {
    }

    public record RentalRequestCreate(
            @NotNull UUID vehicleId,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            @Size(max = 500) String notes) {
    }

    public record ContractConditions(
            BillingFrequency billingFrequency,
            @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal depositAmount,
            @Min(1) Integer mileageLimitKm,
            @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal extraKmRate) {
    }

    public record ContractCreateRequest(
            @NotNull UUID clientId,
            @NotNull UUID vehicleId,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            @Valid ContractConditions conditions,
            @Size(max = 500) String notes) {
    }

    public record ContractUpdateRequest(@Size(max = 500) String notes, @Valid ContractConditions conditions) {
    }

    public record ReasonRequest(@NotBlank @Size(max = 255) String reason) {
        public ReasonRequest {
            reason = reason == null ? null : reason.trim();
        }
    }

    public record DeliveryRequest(
            @NotNull @PositiveOrZero Integer mileageKm,
            @NotNull @Min(0) @Max(100) Short fuelLevelPct,
            @Size(max = 500) String exteriorCondition,
            @Size(max = 500) String interiorCondition,
            Boolean damagesFound,
            @Size(max = 500) String damagesDescription) {
        public boolean hasDamages() {
            return Boolean.TRUE.equals(damagesFound);
        }
    }

    public record ReturnRequest(
            @NotNull @PositiveOrZero Integer mileageKm,
            @NotNull @Min(0) @Max(100) Short fuelLevelPct,
            @Size(max = 500) String exteriorCondition,
            @Size(max = 500) String interiorCondition,
            Boolean damagesFound,
            @Size(max = 500) String damagesDescription,
            @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal fuelCharge,
            @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal damageCharge,
            LocalDate actualReturnDate,
            Boolean sendToMaintenance) {
        public boolean hasDamages() {
            return Boolean.TRUE.equals(damagesFound);
        }

        public boolean toMaintenance() {
            return Boolean.TRUE.equals(sendToMaintenance);
        }
    }

    public record CancelRequest(@NotBlank @Size(max = 255) String reason, @Valid ReturnRequest returnInspection) {
        public CancelRequest {
            reason = reason == null ? null : reason.trim();
        }
    }

    public record ContractFilter(
            String q,
            ContractStatus status,
            UUID clientId,
            UUID vehicleId,
            LocalDate from,
            LocalDate to,
            Boolean pendingApproval) {
    }
}
