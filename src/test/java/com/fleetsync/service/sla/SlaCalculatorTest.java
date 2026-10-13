package com.fleetsync.service.sla;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fleetsync.entity.enums.MeasurementPeriod;
import com.fleetsync.entity.enums.VehicleStatus;
import com.fleetsync.service.sla.SlaCalculator.SlaPeriod;
import com.fleetsync.service.sla.SlaCalculator.StatusChange;

/** PRD-07 §11 casos 1, 2 y 5, y periodos de RN-07-01. */
class SlaCalculatorTest {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final Instant SEP_1 = day(2026, 9, 1);
    private static final Instant OCT_1 = day(2026, 10, 1);

    @Test
    void availability_oneDayInMaintenanceIn30DayMonth_is96_67() {
        BigDecimal value = SlaCalculator.availability(SEP_1, OCT_1, VehicleStatus.ALQUILADO, List.of(
                new StatusChange(day(2026, 9, 10), VehicleStatus.MANTENIMIENTO),
                new StatusChange(day(2026, 9, 11), VehicleStatus.ALQUILADO)));

        assertThat(value).isEqualByComparingTo("96.67");
        assertThat(value.compareTo(new BigDecimal("95.00")) >= 0).isTrue();
    }

    @Test
    void availability_threeDaysDown_is90_andCountsOutOfService() {
        BigDecimal value = SlaCalculator.availability(SEP_1, OCT_1, VehicleStatus.ALQUILADO, List.of(
                new StatusChange(day(2026, 9, 10), VehicleStatus.MANTENIMIENTO),
                new StatusChange(day(2026, 9, 12), VehicleStatus.FUERA_DE_SERVICIO),
                new StatusChange(day(2026, 9, 13), VehicleStatus.ALQUILADO)));

        assertThat(value).isEqualByComparingTo("90.00");
    }

    @Test
    void availability_downAtStartAndUntilEnd_countsWholeWindow() {
        assertThat(SlaCalculator.availability(SEP_1, OCT_1, VehicleStatus.MANTENIMIENTO, List.of()))
                .isEqualByComparingTo("0.00");
        assertThat(SlaCalculator.availability(SEP_1, OCT_1, VehicleStatus.ALQUILADO,
                List.of(new StatusChange(day(2026, 9, 28), VehicleStatus.FUERA_DE_SERVICIO))))
                .isEqualByComparingTo("90.00");
    }

    @Test
    void penalty_fivePercentOfSeptemberRental_is84() {
        // 30 días × S/ 56 = S/ 1 680 → 5 % = S/ 84.00 (caso 5).
        assertThat(SlaCalculator.penalty(new BigDecimal("56.00"), LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 30),
                new BigDecimal("5.00"))).isEqualByComparingTo("84.00");
    }

    @Test
    void onTimeRate_withoutMaintenance_is100() {
        assertThat(SlaCalculator.onTimeRate(0, 0)).isEqualByComparingTo("100.00");
        assertThat(SlaCalculator.onTimeRate(1, 2)).isEqualByComparingTo("50.00");
    }

    @Test
    void periods_areCalendarAlignedAndClippedToContract() {
        LocalDate from = LocalDate.of(2026, 9, 15); // martes
        LocalDate to = LocalDate.of(2026, 10, 14);

        assertThat(SlaCalculator.periods(MeasurementPeriod.MENSUAL, from, to)).containsExactly(
                new SlaPeriod(from, LocalDate.of(2026, 9, 30), LocalDate.of(2026, 9, 30)),
                new SlaPeriod(LocalDate.of(2026, 10, 1), to, LocalDate.of(2026, 10, 31)));
        List<SlaPeriod> weeks = SlaCalculator.periods(MeasurementPeriod.SEMANAL, from, to);
        assertThat(weeks.getFirst()).isEqualTo(new SlaPeriod(from, LocalDate.of(2026, 9, 20), LocalDate.of(2026, 9, 20)));
        assertThat(weeks.get(1).start()).isEqualTo(LocalDate.of(2026, 9, 21));
        assertThat(weeks).hasSize(5);
        assertThat(SlaCalculator.periods(MeasurementPeriod.DIARIO, from, to)).hasSize(30);
        assertThat(SlaCalculator.periods(MeasurementPeriod.CONTRATO, from, to)).containsExactly(new SlaPeriod(from, to, to));
    }

    private static Instant day(int year, int month, int day) {
        return LocalDate.of(year, month, day).atStartOfDay(LIMA).toInstant();
    }
}
