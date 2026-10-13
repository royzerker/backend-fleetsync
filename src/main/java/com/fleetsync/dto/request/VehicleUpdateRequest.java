package com.fleetsync.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;

import com.fleetsync.entity.enums.FuelType;
import com.fleetsync.entity.enums.Transmission;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Edición de vehículo (Fig. 15, PRD-03 HU-03-03). La placa y el estado no se
 * editan aquí. {@code version} es la que el cliente leyó (concurrencia optimista).
 */
public record VehicleUpdateRequest(
        @NotNull UUID modelId,
        @NotNull UUID categoryId,
        @Pattern(regexp = VehicleRules.VIN_PATTERN, message = VehicleRules.VIN_MESSAGE) String vin,
        @NotNull @Min(1990) @Max(2100) Integer manufactureYear,
        @Size(max = 30) String color,
        @NotNull FuelType fuelType,
        @NotNull Transmission transmission,
        @NotNull @Min(1) @Max(60) Integer seats,
        @NotNull @Min(0) Integer mileageKm,
        @NotNull @DecimalMin(value = "0.01", message = "La tarifa debe ser mayor que 0") @Digits(integer = 10, fraction = 2) BigDecimal dailyRate,
        @Size(max = 50) String gpsDeviceId,
        @Size(max = 50) String insurancePolicy,
        LocalDate insuranceExpiry,
        LocalDate technicalReviewExpiry,
        LocalDate soatExpiry,
        @NotNull Integer version) implements VehicleRules.VehicleData {

    public VehicleUpdateRequest {
        vin = VehicleRules.blankToNull(vin == null ? null : vin.toUpperCase(Locale.ROOT));
        gpsDeviceId = VehicleRules.blankToNull(gpsDeviceId);
        color = VehicleRules.blankToNull(color);
        insurancePolicy = VehicleRules.blankToNull(insurancePolicy);
    }
}
