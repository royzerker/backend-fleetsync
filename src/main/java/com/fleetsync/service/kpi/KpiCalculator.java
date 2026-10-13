package com.fleetsync.service.kpi;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.entity.enums.InvoiceStatus;
import com.fleetsync.entity.enums.PaymentStatus;
import com.fleetsync.entity.enums.VehicleStatus;
import com.fleetsync.repository.ContractRepository;
import com.fleetsync.repository.InvoiceRepository;
import com.fleetsync.repository.PaymentRepository;
import com.fleetsync.repository.SlaComplianceRecordRepository;
import com.fleetsync.repository.VehicleRepository;
import com.fleetsync.repository.projection.InvoiceBalance;
import com.fleetsync.repository.projection.KpiProjections.DailyAmount;
import com.fleetsync.service.ClientDelinquencyService;

import lombok.RequiredArgsConstructor;

/**
 * Cálculo en vivo de los KPIs del catálogo (PRD-10 HU-10-01 y HU-10-03). Lo usan el
 * dashboard, los reportes y {@code KpiSnapshotJob}: un único lugar para "ocupación",
 * "ingresos", "morosidad" y "cumplimiento de SLA" (RN-10-01).
 */
@Component
@RequiredArgsConstructor
public class KpiCalculator {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final VehicleRepository vehicleRepository;
    private final PaymentRepository paymentRepository;
    private final InvoiceRepository invoiceRepository;
    private final ContractRepository contractRepository;
    private final SlaComplianceRecordRepository slaRepository;
    private final ClientDelinquencyService delinquencyService;

    /** Vehículos activos por estado (todos los estados, aunque sean 0). */
    public record Fleet(long total, Map<String, Long> byStatus, BigDecimal occupancyPct) {
    }

    /** @param ratePct saldo vencido / total facturado no anulado × 100 */
    public record Delinquency(long clients, BigDecimal overdueBalance, BigDecimal ratePct, List<InvoiceBalance> pastDue) {
    }

    @Transactional(readOnly = true)
    public Fleet fleet() {
        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (VehicleStatus status : VehicleStatus.values()) {
            byStatus.put(status.name(), 0L);
        }
        vehicleRepository.countActiveByStatus().forEach(row -> byStatus.put(row.status().name(), row.count()));
        long total = byStatus.values().stream().mapToLong(Long::longValue).sum();
        return new Fleet(total, byStatus, percentage(byStatus.get(VehicleStatus.ALQUILADO.name()), total));
    }

    /** Σ pagos REGISTRADO con {@code payment_date} en el rango (excluye ANULADO). */
    @Transactional(readOnly = true)
    public BigDecimal revenue(LocalDate from, LocalDate to) {
        return paymentRepository.sumByStatusAndPaymentDateBetween(PaymentStatus.REGISTRADO, from, to);
    }

    /** Ingresos de los últimos {@code months} meses calendario, incluido el actual. */
    @Transactional(readOnly = true)
    public Map<YearMonth, BigDecimal> revenueByMonth(LocalDate today, int months) {
        YearMonth current = YearMonth.from(today);
        Map<YearMonth, BigDecimal> result = new LinkedHashMap<>();
        for (int i = months - 1; i >= 0; i--) {
            result.put(current.minusMonths(i), BigDecimal.ZERO);
        }
        LocalDate from = current.minusMonths(months - 1L).atDay(1);
        for (DailyAmount day : paymentRepository.sumDailyByStatus(PaymentStatus.REGISTRADO, from, today)) {
            result.merge(YearMonth.from(day.date()), day.amount(), BigDecimal::add);
        }
        return result;
    }

    /** Morosidad con la definición única de RN-02-03 ({@link ClientDelinquencyService}). */
    @Transactional(readOnly = true)
    public Delinquency delinquency() {
        List<InvoiceBalance> pastDue = delinquencyService.pastDueInvoices();
        BigDecimal overdue = pastDue.stream().map(InvoiceBalance::balanceDue).reduce(BigDecimal.ZERO, BigDecimal::add);
        long clients = pastDue.stream().map(InvoiceBalance::clientId).distinct().count();
        BigDecimal billed = invoiceRepository.sumTotalByStatusNot(InvoiceStatus.ANULADA);
        BigDecimal rate = billed.signum() == 0 ? BigDecimal.ZERO.setScale(2)
                : overdue.multiply(HUNDRED).divide(billed, 2, RoundingMode.HALF_UP);
        return new Delinquency(clients, overdue, rate, pastDue);
    }

    /** Mediciones conformes / total con fin de periodo en el rango × 100; null sin mediciones. */
    @Transactional(readOnly = true)
    public BigDecimal slaCompliance(LocalDate from, LocalDate to) {
        long total = slaRepository.countByPeriodEndBetween(from, to);
        return total == 0 ? null : percentage(slaRepository.countByCompliantTrueAndPeriodEndBetween(from, to), total);
    }

    @Transactional(readOnly = true)
    public long activeContracts() {
        return contractRepository.countByStatus(ContractStatus.ACTIVO);
    }

    public static BigDecimal percentage(long part, long total) {
        return total == 0 ? BigDecimal.ZERO.setScale(2)
                : BigDecimal.valueOf(part).multiply(HUNDRED).divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
    }
}
