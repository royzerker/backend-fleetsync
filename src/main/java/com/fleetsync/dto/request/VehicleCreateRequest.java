package com.fleetsync.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;

import com.fleetsync.entity.enums.FuelType;
import com.fleetsync.entity.enums.Transmission;
import com.fleetsync.entity.enums.VehicleStatus;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Registro de vehículo (Fig. 14, PRD-03 HU-03-02). */
public record VehicleCreateRequest(
        @NotNull UUID modelId,
        @NotNull UUID categoryId,
        @NotNull @Pattern(regexp = VehicleRules.PLATE_PATTERN, message = VehicleRules.PLATE_MESSAGE) String plate,
        @Pattern(regexp = VehicleRules.VIN_PATTERN, message = VehicleRules.VIN_MESSAGE) String vin,
        @NotNull @Min(1990) @Max(2100) Integer manufactureYear,
        @Size(max = 30) String color,
        FuelType fuelType,
        Transmission transmission,
        @Min(1) @Max(60) Integer seats,
        @Min(0) Integer mileageKm,
        @NotNull @DecimalMin(value = "0.01", message = "La tarifa debe ser mayor que 0") @Digits(integer = 10, fraction = 2) BigDecimal dailyRate,
        @Size(max = 50) String gpsDeviceId,
        @Size(max = 50) String insurancePolicy,
        LocalDate insuranceExpiry,
        LocalDate technicalReviewExpiry,
        LocalDate soatExpiry,
        VehicleStatus initialStatus) implements VehicleRules.VehicleData {

    public VehicleCreateRequest {
        plate = plate == null ? null : plate.trim().toUpperCase(Locale.ROOT);
        vin = VehicleRules.blankToNull(vin == null ? null : vin.toUpperCase(Locale.ROOT));
        gpsDeviceId = VehicleRules.blankToNull(gpsDeviceId);
        color = VehicleRules.blankToNull(color);
        insurancePolicy = VehicleRules.blankToNull(insurancePolicy);
    }
}
