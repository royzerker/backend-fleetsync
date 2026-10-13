package com.fleetsync.service.impl;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.dto.response.AlertResponses.AlertResponse;
import com.fleetsync.dto.response.DashboardResponses.DashboardKpis;
import com.fleetsync.dto.response.DashboardResponses.DashboardResponse;
import com.fleetsync.dto.response.DashboardResponses.MonthAmount;
import com.fleetsync.entity.enums.AlertStatus;
import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.entity.enums.MaintenanceStatus;
import com.fleetsync.mapper.AlertMapper;
import com.fleetsync.repository.AlertRepository;
import com.fleetsync.repository.ContractRepository;
import com.fleetsync.repository.MaintenanceRecordRepository;
import com.fleetsync.security.CurrentUserProvider;
import com.fleetsync.service.DashboardService;
import com.fleetsync.service.cache.DashboardKpiCache;
import com.fleetsync.service.kpi.KpiCalculator;
import com.fleetsync.service.kpi.KpiCalculator.Fleet;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class DashboardServiceImpl implements DashboardService {

    /** "Mantenimientos": en proceso + programados en los próximos 7 días (HU-10-01). */
    private static final int MAINTENANCE_WINDOW_DAYS = 7;

    private final KpiCalculator calculator;
    private final DashboardKpiCache cache;
    private final ContractRepository contractRepository;
    private final MaintenanceRecordRepository maintenanceRepository;
    private final AlertRepository alertRepository;
    private final AlertMapper alertMapper;
    private final CurrentUserProvider currentUserProvider;
    private final FleetsyncProperties properties;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public DashboardResponse get() {
        var permissions = currentUserProvider.get().permissions();
        DashboardKpis kpis = cache.getOrLoad(this::compute);
        boolean fleet = permissions.contains("vehicle.read");
        boolean revenue = permissions.contains("payment.read");
        boolean contracts = permissions.contains("contract.read");
        boolean clients = permissions.contains("client.read");
        // Solicitudes y alertas recientes se leen en vivo (no se cachean).
        Long pendingRequests = contracts ? contractRepository.countByStatusAndApprovedAtIsNull(ContractStatus.PENDIENTE) : null;
        List<AlertResponse> alerts = permissions.contains("alert.read")
                ? alertRepository.findTop5ByStatusOrderByCreatedAtDesc(AlertStatus.ABIERTA).stream()
                        .map(alertMapper::toResponse).toList()
                : null;
        return new DashboardResponse(
                fleet ? kpis.fleetTotal() : null,
                fleet ? kpis.fleetByStatus() : null,
                fleet ? kpis.occupancyRatePct() : null,
                revenue ? kpis.revenueThisMonth() : null,
                revenue ? kpis.revenuePreviousMonthToDate() : null,
                contracts ? kpis.contractsExpiringSoon() : null,
                permissions.contains("maintenance.read") ? kpis.maintenanceUpcoming() : null,
                clients ? kpis.delinquentClients() : null,
                clients ? kpis.overdueBalance() : null,
                pendingRequests,
                alerts,
                revenue ? kpis.revenueLast6Months() : null,
                kpis.generatedAt());
    }

    @Override
    public void invalidate() {
        cache.invalidate();
    }

    private DashboardKpis compute() {
        LocalDate today = LocalDate.now(clock);
        Fleet fleet = calculator.fleet();
        LocalDate monthStart = today.withDayOfMonth(1);
        LocalDate previousStart = monthStart.minusMonths(1);
        // "Mes anterior a la misma fecha": del 1 al mismo día (o al último si el mes es más corto).
        LocalDate previousToDate = previousStart.withDayOfMonth(Math.min(today.getDayOfMonth(), previousStart.lengthOfMonth()));
        long maintenance = maintenanceRepository.countByStatus(MaintenanceStatus.EN_PROCESO)
                + maintenanceRepository.countByStatusAndScheduledDateBetween(MaintenanceStatus.PROGRAMADO, today,
                        today.plusDays(MAINTENANCE_WINDOW_DAYS));
        var delinquency = calculator.delinquency();
        List<MonthAmount> last6 = calculator.revenueByMonth(today, 6).entrySet().stream()
                .map(e -> new MonthAmount(e.getKey().toString(), e.getValue())).toList();
        BigDecimal thisMonth = calculator.revenue(monthStart, today);
        return new DashboardKpis(
                fleet.total(),
                fleet.byStatus(),
                fleet.occupancyPct(),
                thisMonth,
                calculator.revenue(previousStart, previousToDate),
                contractRepository.countByStatusAndEndDateBetween(ContractStatus.ACTIVO, today,
                        today.plusDays(properties.alerts().contractExpiryDays())),
                maintenance,
                delinquency.clients(),
                delinquency.overdueBalance(),
                last6,
                Instant.now(clock));
    }
}
