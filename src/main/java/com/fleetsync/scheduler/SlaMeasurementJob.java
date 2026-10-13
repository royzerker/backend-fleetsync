package com.fleetsync.scheduler;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.UUID;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.repository.ContractSlaRepository;
import com.fleetsync.service.SlaService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Diario 01:00 (PRD-07 HU-07-03): mide los periodos cerrados de los SLA automáticos de
 * contratos en curso o cerrados en los últimos {@value #CLOSED_LOOKBACK_DAYS} días.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SlaMeasurementJob implements ManualJob {

    static final String JOB_NAME = "sla-measurement";
    static final int CLOSED_LOOKBACK_DAYS = 40;

    private final JobLockService jobLockService;
    private final ContractSlaRepository slaRepository;
    private final SlaService slaService;
    private final Clock clock;

    @Scheduled(cron = "${fleetsync.jobs.sla-measurement-cron}", zone = "${fleetsync.timezone}")
    public void run() {
        runNow();
    }

    @Override
    public String name() {
        return JOB_NAME;
    }

    @Override
    public boolean runNow() {
        return jobLockService.runWithLock(JOB_NAME, Duration.ofMinutes(15), this::process);
    }

    void process() {
        LocalDate today = LocalDate.now(clock);
        int created = 0;
        for (UUID id : slaRepository.findIdsToMeasure(EnumSet.of(ContractStatus.ACTIVO, ContractStatus.VENCIDO),
                EnumSet.of(ContractStatus.COMPLETADO, ContractStatus.CANCELADO), today.minusDays(CLOSED_LOOKBACK_DAYS))) {
            try {
                created += slaService.measureDue(id, today);
            } catch (RuntimeException ex) {
                log.error("Medición de SLA: no se pudo medir el SLA {}", id, ex);
            }
        }
        log.info("Medición de SLA: {} mediciones nuevas", created);
    }
}
