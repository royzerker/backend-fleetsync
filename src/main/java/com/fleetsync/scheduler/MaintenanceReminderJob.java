package com.fleetsync.scheduler;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.EnumSet;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.entity.enums.MaintenanceStatus;
import com.fleetsync.repository.MaintenanceRecordRepository;
import com.fleetsync.service.MaintenanceService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Diario 07:00 (PRD-05 §9): alerta MANTENIMIENTO_PROGRAMADO {@code MAINTENANCE_ALERT_DAYS} días antes. */
@Slf4j
@Component
@RequiredArgsConstructor
public class MaintenanceReminderJob implements ManualJob {

    static final String JOB_NAME = "maintenance-reminder";

    private final JobLockService jobLockService;
    private final MaintenanceRecordRepository maintenanceRepository;
    private final MaintenanceService maintenanceService;
    private final FleetsyncProperties properties;
    private final Clock clock;

    @Scheduled(cron = "${fleetsync.jobs.maintenance-reminder-cron}", zone = "${fleetsync.timezone}")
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
        int raised = ContractLifecycleJob.each(maintenanceRepository.findIdsByStatusInAndScheduledDateBetween(
                EnumSet.of(MaintenanceStatus.PROGRAMADO), today, today.plusDays(properties.alerts().maintenanceDays())),
                id -> maintenanceService.remind(id, today));
        log.info("Recordatorio de mantenimientos: {} alertas nuevas", raised);
    }
}
