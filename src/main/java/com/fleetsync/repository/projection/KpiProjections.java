package com.fleetsync.repository.projection;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.fleetsync.entity.enums.PaymentMethod;
import com.fleetsync.entity.enums.VehicleStatus;

/** Proyecciones de las consultas agregadas de KPIs y reportes (PRD-10). */
public final class KpiProjections {

    private KpiProjections() {
    }

    /** Vehículos activos por estado (reemplaza {@code v_fleet_occupancy}). */
    public record StatusCount(VehicleStatus status, long count) {
    }

    /** Ocupación actual de una categoría. */
    public record CategoryOccupancy(String category, long total, long rented) {
    }

    /** Importe de un día (pagos o facturación). */
    public record DailyAmount(LocalDate date, BigDecimal amount) {
    }

    public record MethodAmount(PaymentMethod method, BigDecimal amount) {
    }

    public record CategoryAmount(String category, BigDecimal amount) {
    }
}
