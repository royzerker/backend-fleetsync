package com.fleetsync.scheduler;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.repository.VehicleTelemetryRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Purga diaria de telemetría anterior a {@code TELEMETRY_RETENTION_DAYS}
 * (PRD-04 HU-04-06), en lotes de 5 000 filas, cada uno en su propia transacción.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TelemetryPurgeJob implements ManualJob {

    static final String JOB_NAME = "telemetry-purge";
    static final int BATCH_SIZE = 5_000;

    private final JobLockService jobLockService;
    private final VehicleTelemetryRepository telemetryRepository;
    private final TransactionTemplate transactionTemplate;
    private final FleetsyncProperties properties;
    private final Clock clock;

    @Scheduled(cron = "${fleetsync.jobs.telemetry-purge-cron}", zone = "${fleetsync.timezone}")
    public void run() {
        runNow();
    }

    @Override
    public String name() {
        return JOB_NAME;
    }

    @Override
    public boolean runNow() {
        return jobLockService.runWithLock(JOB_NAME, Duration.ofMinutes(30), this::purge);
    }

    /** @return filas eliminadas */
    long purge() {
        Instant cutoff = Instant.now(clock).minus(Duration.ofDays(properties.tracking().telemetryRetentionDays()));
        long total = 0;
        int deleted;
        do {
            Integer batch = transactionTemplate.execute(status -> telemetryRepository.deleteOlderThan(cutoff, BATCH_SIZE));
            deleted = batch == null ? 0 : batch;
            total += deleted;
        } while (deleted == BATCH_SIZE);
        log.info("Purga de telemetría: {} lecturas anteriores a {} eliminadas", total, cutoff);
        return total;
    }
}
