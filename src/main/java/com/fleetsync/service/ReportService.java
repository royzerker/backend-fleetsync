package com.fleetsync.service;

import java.time.LocalDate;
import java.util.List;

import com.fleetsync.dto.response.ReportResponses.DelinquentClientsReport;
import com.fleetsync.dto.response.ReportResponses.OccupancyReport;
import com.fleetsync.dto.response.ReportResponses.RevenueReport;
import com.fleetsync.dto.response.ReportResponses.SeriesPoint;
import com.fleetsync.entity.enums.PeriodType;

public interface ReportService {
    String INVALID_REPORT_RANGE = "INVALID_REPORT_RANGE";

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

    OccupancyReport occupancy(LocalDate from, LocalDate to, PeriodType groupBy);

    RevenueReport revenue(LocalDate from, LocalDate to, PeriodType groupBy);

    DelinquentClientsReport delinquentClients();

    List<SeriesPoint> metricSeries(String code, PeriodType periodType, LocalDate from, LocalDate to);

    byte[] export(ReportKind kind, LocalDate from, LocalDate to, PeriodType groupBy);
}
