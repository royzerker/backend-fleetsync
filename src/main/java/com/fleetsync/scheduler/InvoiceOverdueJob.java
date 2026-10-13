package com.fleetsync.scheduler;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.entity.enums.InvoiceStatus;
import com.fleetsync.repository.InvoiceRepository;
import com.fleetsync.service.InvoiceService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class InvoiceOverdueJob implements ManualJob {
    static final String JOB_NAME = "invoice-overdue";
    private static final Set<InvoiceStatus> OPEN = EnumSet.of(InvoiceStatus.PENDIENTE, InvoiceStatus.PARCIAL);

    private final JobLockService jobLockService;
    private final InvoiceRepository invoiceRepository;
    private final InvoiceService invoiceService;
    private final FleetsyncProperties properties;
    private final Clock clock;

    @Scheduled(cron = "${fleetsync.jobs.invoice-overdue-cron}", zone = "${fleetsync.timezone}")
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
        int overdue = ContractLifecycleJob.each(invoiceRepository.findIdsByStatusInAndDueDateBefore(OPEN, today),
                id -> invoiceService.markOverdueIfDue(id, today));
        int reminders = ContractLifecycleJob.each(invoiceRepository.findIdsByStatusInAndDueDateBetween(OPEN, today,
                today.plusDays(properties.alerts().invoiceDueDays())), invoiceService::remindDueSoon);
        log.info("Vencimiento de facturas: {} vencidas, {} alertas por vencer", overdue, reminders);
    }
}
