package com.fleetsync.scheduler;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.repository.ContractRepository;
import com.fleetsync.service.ContractService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Diario 00:10 (PRD-06 HU-06-12): contratos ACTIVO vencidos → VENCIDO, solicitudes
 * PENDIENTE no entregadas a tiempo → CANCELADO y alertas CONTRATO_POR_VENCER.
 * Cada contrato se procesa en su propia transacción; un error no detiene el resto.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ContractLifecycleJob implements ManualJob {

    static final String JOB_NAME = "contract-lifecycle";

    private final JobLockService jobLockService;
    private final ContractRepository contractRepository;
    private final ContractService contractService;
    private final FleetsyncProperties properties;
    private final Clock clock;

    @Scheduled(cron = "${fleetsync.jobs.contract-lifecycle-cron}", zone = "${fleetsync.timezone}")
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
        int expired = each(contractRepository.findIdsByStatusAndEndDateBefore(ContractStatus.ACTIVO, today),
                id -> contractService.markExpired(id, today));
        int requests = each(contractRepository.findIdsByStatusAndStartDateBefore(ContractStatus.PENDIENTE, today),
                id -> contractService.expireRequest(id, today));
        int reminders = each(contractRepository.findIdsByStatusAndEndDateBetween(ContractStatus.ACTIVO, today,
                today.plusDays(properties.alerts().contractExpiryDays())), contractService::remindExpiry);
        log.info("Ciclo de contratos: {} vencidos, {} solicitudes expiradas, {} alertas por vencer", expired, requests,
                reminders);
    }

    static int each(List<UUID> ids, Predicate<UUID> action) {
        int changed = 0;
        for (UUID id : ids) {
            try {
                if (action.test(id)) {
                    changed++;
                }
            } catch (RuntimeException ex) {
                log.error("Job: no se pudo procesar {}", id, ex);
            }
        }
        return changed;
    }
}
