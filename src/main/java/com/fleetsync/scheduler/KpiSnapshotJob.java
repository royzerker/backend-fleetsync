package com.fleetsync.scheduler;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.fleetsync.entity.enums.PeriodType;
import com.fleetsync.service.KpiSnapshotService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Diario 01:30 (PRD-10 HU-10-03): snapshot DIARIO de ayer; los lunes también el
 * SEMANAL de la semana cerrada, el día 1 el MENSUAL y el 1 de enero el ANUAL.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class KpiSnapshotJob implements ManualJob {

    static final String JOB_NAME = "kpi-snapshot";

    private final JobLockService jobLockService;
    private final KpiSnapshotService snapshotService;
    private final Clock clock;

    @Scheduled(cron = "${fleetsync.jobs.kpi-snapshot-cron}", zone = "${fleetsync.timezone}")
    public void run() {
        runNow();
    }

    @Override
    public String name() {
        return JOB_NAME;
    }

    @Override
    public boolean runNow() {
        return jobLockService.runWithLock(JOB_NAME, Duration.ofMinutes(10), this::process);
    }

    void process() {
        LocalDate today = LocalDate.now(clock);
        LocalDate yesterday = today.minusDays(1);
        int created = snapshotService.snapshotDay(yesterday);
        if (today.getDayOfWeek() == DayOfWeek.MONDAY) {
            created += snapshotService.aggregate(PeriodType.SEMANAL, today.minusDays(7), yesterday);
        }
        if (today.getDayOfMonth() == 1) {
            created += snapshotService.aggregate(PeriodType.MENSUAL, yesterday.withDayOfMonth(1), yesterday);
            if (today.getDayOfYear() == 1) {
                created += snapshotService.aggregate(PeriodType.ANUAL, yesterday.withDayOfYear(1), yesterday);
            }
        }
        log.info("Snapshots de KPIs: {} nuevos", created);
    }
}
