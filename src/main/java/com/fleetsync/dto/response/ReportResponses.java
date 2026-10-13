package com.fleetsync.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.fleetsync.entity.enums.PaymentMethod;
import com.fleetsync.entity.enums.PeriodType;

/** Responses de reportes (PRD-10 HU-10-04 a HU-10-06). */
public final class ReportResponses {

    private ReportResponses() {
    }

    /** Punto de una serie de KPI ({@code metric_snapshot}). */
    public record SeriesPoint(LocalDate periodStart, LocalDate periodEnd, BigDecimal value) {
    }

    public record CategoryOccupancyRow(String category, long total, long rented, BigDecimal occupancyPct) {
    }

    /** @param average promedio, máximo y mínimo de la serie; null si no hay datos en el rango */
    public record OccupancyReport(
            LocalDate from,
            LocalDate to,
            PeriodType groupBy,
            List<SeriesPoint> series,
            BigDecimal average,
            BigDecimal max,
            BigDecimal min,
            BigDecimal currentOccupancyPct,
            List<CategoryOccupancyRow> byCategory) {
    }

    /** Facturado (emisión, sin anuladas) vs. cobrado (pagos REGISTRADO) en el periodo. */
    public record RevenuePoint(LocalDate periodStart, LocalDate periodEnd, BigDecimal collected, BigDecimal billed) {
    }

    public record MethodRow(PaymentMethod method, BigDecimal amount) {
    }

    public record CategoryRow(String category, BigDecimal amount) {
    }

    public record RevenueReport(
            LocalDate from,
            LocalDate to,
            PeriodType groupBy,
            List<RevenuePoint> series,
            BigDecimal totalCollected,
            BigDecimal totalBilled,
            List<MethodRow> byMethod,
            List<CategoryRow> byCategory) {
    }

    /** Saldo vencido por antigüedad: 1–30, 31–60, 61–90 y más de 90 días. */
    public record AgingBuckets(BigDecimal days1To30, BigDecimal days31To60, BigDecimal days61To90, BigDecimal over90) {
    }

    public record DelinquentClientRow(
            UUID clientId,
            String clientName,
            String document,
            String phone,
            BigDecimal overdueBalance,
            int overdueInvoices,
            long maxDaysOverdue,
            AgingBuckets aging) {
    }

    public record DelinquentClientsReport(
            LocalDate asOf,
            List<DelinquentClientRow> clients,
            BigDecimal totalOverdue,
            AgingBuckets totals) {
    }
}
