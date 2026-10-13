package com.fleetsync.service;

import java.time.LocalDate;
import java.util.List;

import com.fleetsync.dto.response.ReportResponses.DelinquentClientsReport;
import com.fleetsync.dto.response.ReportResponses.OccupancyReport;
import com.fleetsync.dto.response.ReportResponses.RevenueReport;
import com.fleetsync.dto.response.ReportResponses.SeriesPoint;
import com.fleetsync.entity.enums.PeriodType;

/** Reportes de ocupación, ingresos y morosidad, y su exportación CSV (PRD-10 HU-10-04 a 10-07). */
public interface ReportService {

    String INVALID_REPORT_RANGE = "INVALID_REPORT_RANGE";

    /** Reportes exportables: el segmento de ruta de {@code /reports/{report}/export}. */
    enum ReportKind {
        OCCUPANCY("occupancy", "ocupacion"),
        REVENUE("revenue", "ingresos"),
        DELINQUENT_CLIENTS("delinquent-clients", "morosos");

        private final String path;
        private final String fileName;

        ReportKind(String path, String fileName) {
            this.path = path;
            this.fileName = fileName;
        }

        public String path() {
            return path;
        }

        public String fileName() {
            return fileName;
        }
    }

    /** Serie histórica desde {@code metric_snapshot} (RN-10-03) y ocupación actual por categoría. */
    OccupancyReport occupancy(LocalDate from, LocalDate to, PeriodType groupBy);

    /** Cobrado vs. facturado por periodo, por método de pago y por categoría (en vivo). */
    RevenueReport revenue(LocalDate from, LocalDate to, PeriodType groupBy);

    DelinquentClientsReport delinquentClients();

    List<SeriesPoint> metricSeries(String code, PeriodType periodType, LocalDate from, LocalDate to);

    /** CSV UTF-8 con BOM y separador {@code ;} (HU-10-07). */
    byte[] export(ReportKind kind, LocalDate from, LocalDate to, PeriodType groupBy);
}
