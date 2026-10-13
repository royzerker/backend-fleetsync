package com.fleetsync.controller;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fleetsync.dto.response.DashboardResponses.DashboardResponse;
import com.fleetsync.dto.response.ReportResponses.DelinquentClientsReport;
import com.fleetsync.dto.response.ReportResponses.OccupancyReport;
import com.fleetsync.dto.response.ReportResponses.RevenueReport;
import com.fleetsync.dto.response.ReportResponses.SeriesPoint;
import com.fleetsync.entity.enums.PeriodType;
import com.fleetsync.exception.ResourceNotFoundException;
import com.fleetsync.service.DashboardService;
import com.fleetsync.service.ReportService;
import com.fleetsync.service.ReportService.ReportKind;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/** Dashboard de KPIs y reportes (PRD-10). Sin {@code from}/{@code to}: últimos 30 días. */
@Tag(name = "Dashboard y reportes")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ReportController {

    private static final int DEFAULT_DAYS = 30;
    private static final MediaType CSV = new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8);

    private final DashboardService dashboardService;
    private final ReportService reportService;
    private final Clock clock;

    @Operation(summary = "Dashboard del personal", description = "Permiso: dashboard.read. Las tarjetas de módulos sin "
            + "permiso llegan en null. Caché Redis de 5 min invalidada por eventos (aviso en /topic/dashboard.kpis).")
    @PreAuthorize("hasAuthority('dashboard.read')")
    @GetMapping("/dashboard")
    public DashboardResponse dashboard() {
        return dashboardService.get();
    }

    @Operation(summary = "Reporte de ocupación", description = "Permiso: report.read. Serie desde metric_snapshot; "
            + "rango máximo 2 años, DIARIO hasta 92 días (422 INVALID_REPORT_RANGE).")
    @PreAuthorize("hasAuthority('report.read')")
    @GetMapping("/reports/occupancy")
    public OccupancyReport occupancy(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "DIARIO") PeriodType groupBy) {
        return reportService.occupancy(from(from), to(to), groupBy);
    }

    @Operation(summary = "Reporte de ingresos", description = "Permiso: report.read. Cobrado vs. facturado por periodo, "
            + "por método de pago y por categoría.")
    @PreAuthorize("hasAuthority('report.read')")
    @GetMapping("/reports/revenue")
    public RevenueReport revenue(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "DIARIO") PeriodType groupBy) {
        return reportService.revenue(from(from), to(to), groupBy);
    }

    @Operation(summary = "Reporte de clientes morosos", description = "Permiso: report.read. Saldo vencido por tramos.")
    @PreAuthorize("hasAuthority('report.read')")
    @GetMapping("/reports/delinquent-clients")
    public DelinquentClientsReport delinquentClients() {
        return reportService.delinquentClients();
    }

    @Operation(summary = "Exportar reporte a CSV", description = "Permiso: report.export. `report`: occupancy, revenue "
            + "o delinquent-clients; mismos filtros que el reporte. UTF-8 con BOM y separador ';'.")
    @PreAuthorize("hasAuthority('report.export')")
    @GetMapping("/reports/{report}/export")
    public ResponseEntity<byte[]> export(@PathVariable String report,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "DIARIO") PeriodType groupBy) {
        ReportKind kind = Arrays.stream(ReportKind.values()).filter(k -> k.path().equals(report)).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("No existe el reporte " + report + "."));
        LocalDate start = from(from);
        LocalDate end = to(to);
        String fileName = kind == ReportKind.DELINQUENT_CLIENTS ? kind.fileName() + "-" + LocalDate.now(clock) + ".csv"
                : kind.fileName() + "-" + start + "_" + end + ".csv";
        return ResponseEntity.ok()
                .contentType(CSV)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(fileName).build().toString())
                .body(reportService.export(kind, start, end, groupBy));
    }

    @Operation(summary = "Serie de un KPI", description = "Permiso: report.read. Snapshots de metric_snapshot.")
    @PreAuthorize("hasAuthority('report.read')")
    @GetMapping("/metrics/{code}/snapshots")
    public List<SeriesPoint> snapshots(@PathVariable String code,
            @RequestParam(defaultValue = "DIARIO") PeriodType periodType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return reportService.metricSeries(code, periodType, from(from), to(to));
    }

    private LocalDate to(LocalDate to) {
        return to != null ? to : LocalDate.now(clock);
    }

    private LocalDate from(LocalDate from) {
        return from != null ? from : LocalDate.now(clock).minusDays(DEFAULT_DAYS - 1L);
    }
}
