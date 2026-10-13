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

/** Requests de contratos y actas (PRD-06). */
public final class ContractRequests {

    private ContractRequests() {
    }

    /** Cotización sin efectos (POST /contracts/quote). */
    public record ContractQuoteRequest(@NotNull UUID vehicleId, @NotNull LocalDate startDate, @NotNull LocalDate endDate) {
    }

    /** Solicitud del cliente (HU-06-01). */
    public record RentalRequestCreate(
            @NotNull UUID vehicleId,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            @Size(max = 500) String notes) {
    }

    /** Condiciones que el personal fija al crear o aprobar (HU-06-02 y HU-06-03). */
    public record ContractConditions(
            BillingFrequency billingFrequency,
            @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal depositAmount,
            @Min(1) Integer mileageLimitKm,
            @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal extraKmRate) {
    }

    /** Contrato creado por el personal: queda PENDIENTE ya aprobado (HU-06-02). */
    public record ContractCreateRequest(
            @NotNull UUID clientId,
            @NotNull UUID vehicleId,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            @Valid ContractConditions conditions,
            @Size(max = 500) String notes) {
    }

    /** Notas y, solo en PENDIENTE, condiciones (RN-06-10). */
    public record ContractUpdateRequest(@Size(max = 500) String notes, @Valid ContractConditions conditions) {
    }

    public record ReasonRequest(@NotBlank @Size(max = 255) String reason) {

        public ReasonRequest {
            reason = reason == null ? null : reason.trim();
        }
    }

    /** Acta de entrega (HU-06-04). */
    public record DeliveryRequest(
            @NotNull @PositiveOrZero Integer mileageKm,
            @NotNull @Min(0) @Max(100) Short fuelLevelPct,
            @Size(max = 500) String exteriorCondition,
            @Size(max = 500) String interiorCondition,
            Boolean damagesFound,
            @Size(max = 500) String damagesDescription) {

        /** Los indicadores opcionales ausentes valen false (Jackson 3 no admite null en primitivos). */
        public boolean hasDamages() {
            return Boolean.TRUE.equals(damagesFound);
        }
    }

    /** Acta de devolución con cargos manuales (HU-06-05); también se usa en la terminación anticipada. */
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

    /** Cancelación (HU-06-06): el acta es obligatoria si el contrato está ACTIVO. */
    public record CancelRequest(@NotBlank @Size(max = 255) String reason, @Valid ReturnRequest returnInspection) {

        public CancelRequest {
            reason = reason == null ? null : reason.trim();
        }
    }

    /** Filtros de la tabla de alquileres (HU-06-07). {@code from}/{@code to} sobre el periodo del contrato. */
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
