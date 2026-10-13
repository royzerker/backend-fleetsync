package com.fleetsync.scheduler;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.EnumSet;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.entity.Vehicle;
import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.repository.ContractRepository;
import com.fleetsync.repository.VehicleRepository;
import com.fleetsync.service.ExpiryAlertService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Diario 07:10 (PRD-09 §7): SOAT, revisión técnica y seguro de los vehículos activos,
 * y licencias de clientes con contratos abiertos ({@code DOCUMENT_EXPIRY_ALERT_DAYS}).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocumentExpiryJob implements ManualJob {

    static final String JOB_NAME = "document-expiry";

    private final JobLockService jobLockService;
    private final VehicleRepository vehicleRepository;
    private final ContractRepository contractRepository;
    private final ExpiryAlertService expiryAlertService;
    private final FleetsyncProperties properties;
    private final Clock clock;

    @Scheduled(cron = "${fleetsync.jobs.document-expiry-cron}", zone = "${fleetsync.timezone}")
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
        int vehicles = 0;
        for (Vehicle vehicle : vehicleRepository.findAll()) {
            if (!vehicle.isActive()) {
                continue;
            }
            try {
                vehicles += expiryAlertService.checkVehicle(vehicle.getId(), today);
            } catch (RuntimeException ex) {
                log.error("Vencimiento de documentos: no se pudo revisar {}", vehicle.getPlate(), ex);
            }
        }
        int licenses = ContractLifecycleJob.each(contractRepository.findIdsWithClientLicenseExpiringBy(
                EnumSet.of(ContractStatus.PENDIENTE, ContractStatus.ACTIVO, ContractStatus.VENCIDO),
                today.plusDays(properties.alerts().documentExpiryDays())),
                id -> expiryAlertService.checkClientLicense(id, today));
        log.info("Vencimiento de documentos: {} alertas de vehículos, {} de licencias", vehicles, licenses);
    }
}
