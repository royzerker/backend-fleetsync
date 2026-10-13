package com.fleetsync.scheduler;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.fleetsync.entity.enums.BillingFrequency;
import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.repository.ContractRepository;
import com.fleetsync.service.InvoiceService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Diario 00:20 (PRD-08 HU-08-02): facturas de los periodos iniciados de contratos ACTIVO periódicos. */
@Slf4j
@Component
@RequiredArgsConstructor
public class PeriodicInvoiceJob implements ManualJob {

    static final String JOB_NAME = "periodic-invoice";

    private final JobLockService jobLockService;
    private final ContractRepository contractRepository;
    private final InvoiceService invoiceService;
    private final Clock clock;

    @Scheduled(cron = "${fleetsync.jobs.periodic-invoice-cron}", zone = "${fleetsync.timezone}")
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
        int issued = 0;
        for (var id : contractRepository.findIdsByStatusAndBillingFrequencyNot(ContractStatus.ACTIVO, BillingFrequency.UNICA)) {
            try {
                issued += invoiceService.issueDuePeriodInvoices(id, today);
            } catch (RuntimeException ex) {
                log.error("Facturación periódica: no se pudo procesar el contrato {}", id, ex);
            }
        }
        log.info("Facturación periódica: {} facturas emitidas", issued);
    }
}
