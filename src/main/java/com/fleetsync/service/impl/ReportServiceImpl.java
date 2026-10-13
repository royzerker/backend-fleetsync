package com.fleetsync.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.dto.response.ReportResponses.AgingBuckets;
import com.fleetsync.dto.response.ReportResponses.CategoryOccupancyRow;
import com.fleetsync.dto.response.ReportResponses.CategoryRow;
import com.fleetsync.dto.response.ReportResponses.DelinquentClientRow;
import com.fleetsync.dto.response.ReportResponses.DelinquentClientsReport;
import com.fleetsync.dto.response.ReportResponses.MethodRow;
import com.fleetsync.dto.response.ReportResponses.OccupancyReport;
import com.fleetsync.dto.response.ReportResponses.RevenuePoint;
import com.fleetsync.dto.response.ReportResponses.RevenueReport;
import com.fleetsync.dto.response.ReportResponses.SeriesPoint;
import com.fleetsync.entity.Client;
import com.fleetsync.entity.MetricSnapshot;
import com.fleetsync.entity.enums.InvoiceStatus;
import com.fleetsync.entity.enums.PaymentStatus;
import com.fleetsync.entity.enums.PeriodType;
import com.fleetsync.exception.BusinessRuleException;
import com.fleetsync.exception.ResourceNotFoundException;
import com.fleetsync.repository.ClientRepository;
import com.fleetsync.repository.InvoiceRepository;
import com.fleetsync.repository.MetricDefinitionRepository;
import com.fleetsync.repository.MetricSnapshotRepository;
import com.fleetsync.repository.PaymentRepository;
import com.fleetsync.repository.VehicleRepository;
import com.fleetsync.repository.projection.InvoiceBalance;
import com.fleetsync.repository.projection.KpiProjections.DailyAmount;
import com.fleetsync.service.KpiSnapshotService;
import com.fleetsync.service.ReportService;
import com.fleetsync.service.kpi.KpiCalculator;
import com.fleetsync.service.report.CsvWriter;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ReportServiceImpl implements ReportService {

    /** RN-10-04: rango máximo 2 años; agrupación diaria hasta 92 días. */
    private static final int MAX_DAILY_DAYS = 92;
    private static final Map<PeriodType, String> GROUP_LABELS = Map.of(PeriodType.DIARIO, "Día", PeriodType.SEMANAL,
            "Semana", PeriodType.MENSUAL, "Mes", PeriodType.ANUAL, "Año");

    private final MetricSnapshotRepository snapshotRepository;
    private final MetricDefinitionRepository definitionRepository;
    private final VehicleRepository vehicleRepository;
    private final PaymentRepository paymentRepository;
    private final InvoiceRepository invoiceRepository;
    private final ClientRepository clientRepository;
    private final KpiCalculator calculator;
    private final Clock clock;

    // ------------------------------------------------------------------ ocupación (HU-10-04)

    @Override
    @Transactional(readOnly = true)
    public OccupancyReport occupancy(LocalDate from, LocalDate to, PeriodType groupBy) {
        validate(from, to, groupBy);
        List<SeriesPoint> series = metricSeries(KpiSnapshotService.OCUPACION_FLOTA, groupBy, from, to);
        List<BigDecimal> values = series.stream().map(SeriesPoint::value).toList();
        BigDecimal average = values.isEmpty() ? null
                : values.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                        .divide(BigDecimal.valueOf(values.size()), 2, RoundingMode.HALF_UP);
        List<CategoryOccupancyRow> byCategory = vehicleRepository.occupancyByCategory().stream()
                .map(row -> new CategoryOccupancyRow(row.category(), row.total(), row.rented(),
                        KpiCalculator.percentage(row.rented(), row.total())))
                .toList();
        return new OccupancyReport(from, to, groupBy, series, average,
                values.stream().max(Comparator.naturalOrder()).orElse(null),
                values.stream().min(Comparator.naturalOrder()).orElse(null),
                calculator.fleet().occupancyPct(), byCategory);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SeriesPoint> metricSeries(String code, PeriodType periodType, LocalDate from, LocalDate to) {
        if (definitionRepository.findByCode(code).isEmpty()) {
            throw new ResourceNotFoundException("No existe el indicador " + code + ".");
        }
        // Un periodo semanal o mensual que empieza antes de `from` también se incluye si lo cruza.
        return snapshotRepository.findByMetricDefinitionCodeAndPeriodTypeAndPeriodStartBetweenOrderByPeriodStart(code,
                periodType, alignStart(periodType, from), to).stream()
                .map(s -> new SeriesPoint(s.getPeriodStart(), s.getPeriodEnd(), scale(s)))
                .toList();
    }

    // ------------------------------------------------------------------ ingresos (HU-10-05)

    @Override
    @Transactional(readOnly = true)
    public RevenueReport revenue(LocalDate from, LocalDate to, PeriodType groupBy) {
        validate(from, to, groupBy);
        Map<LocalDate, BigDecimal> collected = byDay(paymentRepository.sumDailyByStatus(PaymentStatus.REGISTRADO, from, to));
        Map<LocalDate, BigDecimal> billed = byDay(invoiceRepository.sumDailyIssued(InvoiceStatus.ANULADA, from, to));
        List<RevenuePoint> series = new ArrayList<>();
        for (LocalDate[] bucket : buckets(groupBy, from, to)) {
            series.add(new RevenuePoint(bucket[0], bucket[1], sum(collected, bucket[0], bucket[1]),
                    sum(billed, bucket[0], bucket[1])));
        }
        return new RevenueReport(from, to, groupBy, series,
                series.stream().map(RevenuePoint::collected).reduce(BigDecimal.ZERO, BigDecimal::add),
                series.stream().map(RevenuePoint::billed).reduce(BigDecimal.ZERO, BigDecimal::add),
                paymentRepository.sumByMethod(PaymentStatus.REGISTRADO, from, to).stream()
                        .map(m -> new MethodRow(m.method(), m.amount())).toList(),
                paymentRepository.sumByCategory(PaymentStatus.REGISTRADO, from, to).stream()
                        .map(c -> new CategoryRow(c.category(), c.amount())).toList());
    }

    // ------------------------------------------------------------------ morosos (HU-10-06)

    @Override
    @Transactional(readOnly = true)
    public DelinquentClientsReport delinquentClients() {
        LocalDate today = LocalDate.now(clock);
        Map<UUID, List<InvoiceBalance>> byClient = calculator.delinquency().pastDue().stream()
                .collect(Collectors.groupingBy(InvoiceBalance::clientId, LinkedHashMap::new, Collectors.toList()));
        Map<UUID, Client> clients = clientRepository.findAllById(byClient.keySet()).stream()
                .collect(Collectors.toMap(Client::getId, Function.identity()));
        List<DelinquentClientRow> rows = new ArrayList<>();
        BigDecimal[] totals = zeros();
        for (var entry : byClient.entrySet()) {
            BigDecimal[] aging = zeros();
            long maxDays = 0;
            BigDecimal overdue = BigDecimal.ZERO;
            for (InvoiceBalance invoice : entry.getValue()) {
                long days = invoice.daysOverdue(today);
                int bucket = days <= 30 ? 0 : days <= 60 ? 1 : days <= 90 ? 2 : 3;
                aging[bucket] = aging[bucket].add(invoice.balanceDue());
                totals[bucket] = totals[bucket].add(invoice.balanceDue());
                overdue = overdue.add(invoice.balanceDue());
                maxDays = Math.max(maxDays, days);
            }
            Client client = clients.get(entry.getKey());
            rows.add(new DelinquentClientRow(entry.getKey(), client.getFullName(),
                    client.getDocumentType() + " " + client.getDocumentNumber(), client.getPhone(), overdue,
                    entry.getValue().size(), maxDays, buckets(aging)));
        }
        rows.sort(Comparator.comparing(DelinquentClientRow::overdueBalance).reversed());
        BigDecimal total = rows.stream().map(DelinquentClientRow::overdueBalance).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new DelinquentClientsReport(today, rows, total, buckets(totals));
    }

    // ------------------------------------------------------------------ CSV (HU-10-07)

    @Override
    @Transactional(readOnly = true)
    public byte[] export(ReportKind kind, LocalDate from, LocalDate to, PeriodType groupBy) {
        CsvWriter csv = new CsvWriter();
        switch (kind) {
            case OCCUPANCY -> {
                OccupancyReport report = occupancy(from, to, groupBy);
                csv.row("Reporte de ocupación de flota", report.from(), report.to()).blank();
                csv.row(GROUP_LABELS.get(groupBy) + " (inicio)", "Fin", "Ocupación %");
                report.series().forEach(p -> csv.row(p.periodStart(), p.periodEnd(), p.value()));
                csv.blank().row("Promedio %", report.average()).row("Máximo %", report.max()).row("Mínimo %", report.min());
                csv.blank().row("Categoría", "Vehículos activos", "Alquilados", "Ocupación actual %");
                report.byCategory().forEach(c -> csv.row(c.category(), c.total(), c.rented(), c.occupancyPct()));
            }
            case REVENUE -> {
                RevenueReport report = revenue(from, to, groupBy);
                csv.row("Reporte de ingresos (PEN)", report.from(), report.to()).blank();
                csv.row(GROUP_LABELS.get(groupBy) + " (inicio)", "Fin", "Cobrado", "Facturado");
                report.series().forEach(p -> csv.row(p.periodStart(), p.periodEnd(), p.collected(), p.billed()));
                csv.row("Total", "", report.totalCollected(), report.totalBilled());
                csv.blank().row("Método de pago", "Cobrado");
                report.byMethod().forEach(m -> csv.row(m.method(), m.amount()));
                csv.blank().row("Categoría", "Cobrado");
                report.byCategory().forEach(c -> csv.row(c.category(), c.amount()));
            }
            case DELINQUENT_CLIENTS -> {
                DelinquentClientsReport report = delinquentClients();
                csv.row("Clientes morosos al", report.asOf()).blank();
                csv.row("Cliente", "Documento", "Teléfono", "Saldo vencido", "Facturas vencidas", "Días máx. de atraso",
                        "1-30 días", "31-60 días", "61-90 días", "Más de 90 días");
                report.clients().forEach(c -> csv.row(c.clientName(), c.document(), c.phone(), c.overdueBalance(),
                        c.overdueInvoices(), c.maxDaysOverdue(), c.aging().days1To30(), c.aging().days31To60(),
                        c.aging().days61To90(), c.aging().over90()));
                AgingBuckets t = report.totals();
                csv.row("Total", "", "", report.totalOverdue(), "", "", t.days1To30(), t.days31To60(), t.days61To90(),
                        t.over90());
            }
        }
        return csv.toBytes();
    }

    // ------------------------------------------------------------------ auxiliares

    private static void validate(LocalDate from, LocalDate to, PeriodType groupBy) {
        if (from.isAfter(to)) {
            throw new BusinessRuleException(INVALID_REPORT_RANGE, "La fecha de inicio debe ser anterior a la de fin.");
        }
        if (to.isAfter(from.plusYears(2))) {
            throw new BusinessRuleException(INVALID_REPORT_RANGE, "El rango máximo de un reporte es de 2 años.");
        }
        if (groupBy == PeriodType.DIARIO && ChronoUnit.DAYS.between(from, to) + 1 > MAX_DAILY_DAYS) {
            throw new BusinessRuleException(INVALID_REPORT_RANGE,
                    "La agrupación por día admite hasta " + MAX_DAILY_DAYS + " días; agrupa por semana o mes.");
        }
    }

    /** Periodos de calendario que cubren [from, to], recortados al rango: semana lunes–domingo. */
    static List<LocalDate[]> buckets(PeriodType groupBy, LocalDate from, LocalDate to) {
        List<LocalDate[]> buckets = new ArrayList<>();
        LocalDate cursor = from;
        while (!cursor.isAfter(to)) {
            LocalDate end = switch (groupBy) {
                case DIARIO -> cursor;
                case SEMANAL -> cursor.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
                case MENSUAL -> cursor.with(TemporalAdjusters.lastDayOfMonth());
                case ANUAL -> cursor.with(TemporalAdjusters.lastDayOfYear());
            };
            LocalDate clipped = end.isAfter(to) ? to : end;
            buckets.add(new LocalDate[] { cursor, clipped });
            cursor = clipped.plusDays(1);
        }
        return buckets;
    }

    private static LocalDate alignStart(PeriodType type, LocalDate date) {
        return switch (type) {
            case DIARIO -> date;
            case SEMANAL -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MENSUAL -> date.withDayOfMonth(1);
            case ANUAL -> date.withDayOfYear(1);
        };
    }

    private static Map<LocalDate, BigDecimal> byDay(List<DailyAmount> rows) {
        return rows.stream().collect(Collectors.toMap(DailyAmount::date, DailyAmount::amount, BigDecimal::add));
    }

    private static BigDecimal sum(Map<LocalDate, BigDecimal> byDay, LocalDate from, LocalDate to) {
        BigDecimal total = BigDecimal.ZERO;
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            total = total.add(byDay.getOrDefault(day, BigDecimal.ZERO));
        }
        return total;
    }

    private static BigDecimal scale(MetricSnapshot snapshot) {
        return snapshot.getMetricValue().setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal[] zeros() {
        return new BigDecimal[] { BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO };
    }

    private static AgingBuckets buckets(BigDecimal[] values) {
        return new AgingBuckets(values[0], values[1], values[2], values[3]);
    }
}
