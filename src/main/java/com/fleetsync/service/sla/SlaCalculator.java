package com.fleetsync.service.sla;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import com.fleetsync.entity.enums.MeasurementPeriod;
import com.fleetsync.entity.enums.VehicleStatus;
import com.fleetsync.service.billing.BillingCalculator;

/** Reglas de cálculo de SLA (PRD-07 RN-07-01, HU-07-03 y HU-07-05). Funciones puras. */
public final class SlaCalculator {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    /** Estados en que el vehículo no está operativo para el cliente. */
    private static final Set<VehicleStatus> DOWN = EnumSet.of(VehicleStatus.MANTENIMIENTO, VehicleStatus.FUERA_DE_SERVICIO);

    public static final String AVAILABILITY = "DISPONIBILIDAD";
    public static final String MAINTENANCE_ON_TIME = "MANTENIMIENTO_A_TIEMPO";
    /** Métricas que mide el job; el resto se registra a mano (HU-07-04). */
    private static final Set<String> AUTOMATIC = Set.of(AVAILABILITY, MAINTENANCE_ON_TIME);

    private SlaCalculator() {
    }

    /**
     * Periodo medible: {@code start}/{@code end} recortados al contrato y
     * {@code calendarEnd} = fin natural del periodo (domingo, fin de mes…).
     */
    public record SlaPeriod(LocalDate start, LocalDate end, LocalDate calendarEnd) {
    }

    /** Cambio de estado del vehículo. */
    public record StatusChange(Instant at, VehicleStatus status) {
    }

    public static boolean isAutomatic(String metricCode) {
        return AUTOMATIC.contains(metricCode);
    }

    /**
     * Periodos de {@code type} que intersectan [{@code from}, {@code to}] (RN-07-01):
     * DIARIO cada día, SEMANAL lunes–domingo, MENSUAL mes calendario, CONTRATO todo el rango.
     */
    public static List<SlaPeriod> periods(MeasurementPeriod type, LocalDate from, LocalDate to) {
        List<SlaPeriod> periods = new ArrayList<>();
        if (to.isBefore(from)) {
            return periods;
        }
        if (type == MeasurementPeriod.CONTRATO) {
            periods.add(new SlaPeriod(from, to, to));
            return periods;
        }
        LocalDate cursor = from;
        while (!cursor.isAfter(to)) {
            LocalDate calendarEnd = switch (type) {
                case DIARIO -> cursor;
                case SEMANAL -> cursor.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
                case MENSUAL -> cursor.with(TemporalAdjusters.lastDayOfMonth());
                case CONTRATO -> throw new IllegalStateException();
            };
            periods.add(new SlaPeriod(cursor, calendarEnd.isAfter(to) ? to : calendarEnd, calendarEnd));
            cursor = calendarEnd.plusDays(1);
        }
        return periods;
    }

    /**
     * DISPONIBILIDAD = tiempo en que el vehículo no estuvo en MANTENIMIENTO ni
     * FUERA_DE_SERVICIO / tiempo total de la ventana × 100 (HU-07-03).
     *
     * @param initial estado vigente al inicio de la ventana
     * @param changes cambios dentro de la ventana, en orden cronológico
     */
    public static BigDecimal availability(Instant from, Instant to, VehicleStatus initial, List<StatusChange> changes) {
        long total = Duration.between(from, to).toSeconds();
        if (total <= 0) {
            return HUNDRED.setScale(2);
        }
        long down = 0;
        Instant cursor = from;
        VehicleStatus status = initial;
        for (StatusChange change : changes) {
            Instant at = change.at().isBefore(from) ? from : change.at().isAfter(to) ? to : change.at();
            if (DOWN.contains(status)) {
                down += Duration.between(cursor, at).toSeconds();
            }
            cursor = at;
            status = change.status();
        }
        if (DOWN.contains(status)) {
            down += Duration.between(cursor, to).toSeconds();
        }
        return percentage(total - down, total);
    }

    /** MANTENIMIENTO_A_TIEMPO: sin mantenimientos en el periodo → 100 (HU-07-03). */
    public static BigDecimal onTimeRate(long onTime, long total) {
        return total == 0 ? HUNDRED.setScale(2) : percentage(onTime, total);
    }

    /** Descuento con IGV: {@code penalty_pct} % del alquiler del periodo medido (HU-07-05). */
    public static BigDecimal penalty(BigDecimal dailyRate, LocalDate start, LocalDate end, BigDecimal penaltyPct) {
        BigDecimal rental = BillingCalculator.rentalTotal(dailyRate, start, end);
        return rental.multiply(penaltyPct).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal percentage(long part, long total) {
        return BigDecimal.valueOf(part).multiply(HUNDRED).divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
    }
}
