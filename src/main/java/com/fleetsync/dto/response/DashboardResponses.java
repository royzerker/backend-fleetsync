package com.fleetsync.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.fleetsync.dto.response.AlertResponses.AlertResponse;

/** Responses del dashboard del personal (PRD-10 HU-10-01). */
public final class DashboardResponses {

    private DashboardResponses() {
    }

    /** Ingresos de un mes ({@code yyyy-MM}). */
    public record MonthAmount(String period, BigDecimal amount) {
    }

    /**
     * KPIs calculados en vivo y cacheados en Redis (5 min, invalidados por eventos).
     * No dependen del usuario; el filtro por permisos se aplica al responder.
     */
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

    /**
     * Tarjetas según los permisos del usuario: un campo es {@code null} si no puede
     * ver su módulo (flota: vehicle.read, ingresos: payment.read, contratos y
     * solicitudes: contract.read, mantenimiento: maintenance.read, morosos:
     * client.read, alertas: alert.read).
     */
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
