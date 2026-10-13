package com.fleetsync.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import com.fleetsync.entity.enums.FuelType;
import com.fleetsync.entity.enums.Transmission;

/** Formatos de datos de vehículos (PRD-03 RN-03-01 y RN-03-03) compartidos por los requests. */
public final class VehicleRules {

    /** Placa peruana: ABC-123 (letras o números en el primer bloque). */
    public static final String PLATE_PATTERN = "^[A-Z0-9]{3}-[0-9]{3}$";
    public static final String PLATE_MESSAGE = "La placa debe tener el formato ABC-123";

    /** VIN de 17 caracteres sin I, O ni Q. */
    public static final String VIN_PATTERN = "^[A-HJ-NPR-Z0-9]{17}$";
    public static final String VIN_MESSAGE = "El VIN debe tener 17 caracteres alfanuméricos (sin I, O ni Q)";

    private VehicleRules() {
    }

    /** Datos comunes de alta y edición, para mapearlos con el mismo código. */
    public interface VehicleData {
        UUID modelId();

        UUID categoryId();

        String vin();

        Integer manufactureYear();

        String color();

        FuelType fuelType();

        Transmission transmission();

        Integer seats();

        Integer mileageKm();

        BigDecimal dailyRate();

        String gpsDeviceId();

        String insurancePolicy();

        LocalDate insuranceExpiry();

        LocalDate technicalReviewExpiry();

        LocalDate soatExpiry();
    }

    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
