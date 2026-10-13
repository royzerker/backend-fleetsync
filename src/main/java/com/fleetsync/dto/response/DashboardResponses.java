package com.fleetsync.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.fleetsync.dto.response.AlertResponses.AlertResponse;

public final class DashboardResponses {
    private DashboardResponses() {
    }

    public record MonthAmount(String period, BigDecimal amount) {
    }

    public record DashboardKpis(
            long fleetTotal,
            Map<String, Long> fleetByStatus,
            BigDecimal occupancyRatePct,
            BigDecimal revenueThisMonth,
            BigDecimal revenuePreviousMonthToDate,
            long contractsExpiringSoon,
            long maintenanceUpcoming,
            long delinquentClients,
            BigDecimal overdueBalance,
            List<MonthAmount> revenueLast6Months,
            Instant generatedAt) {
    }

    public record DashboardResponse(
            Long fleetTotal,
            Map<String, Long> fleetByStatus,
            BigDecimal occupancyRatePct,
            BigDecimal revenueThisMonth,
            BigDecimal revenuePreviousMonthToDate,
            Long contractsExpiringSoon,
            Long maintenanceUpcoming,
            Long delinquentClients,
            BigDecimal overdueBalance,
            Long pendingRequests,
            List<AlertResponse> recentAlerts,
            List<MonthAmount> revenueLast6Months,
            Instant generatedAt) {
    }
}
