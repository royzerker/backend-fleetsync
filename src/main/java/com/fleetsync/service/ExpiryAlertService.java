package com.fleetsync.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.entity.Client;
import com.fleetsync.entity.Contract;
import com.fleetsync.entity.Vehicle;
import com.fleetsync.entity.enums.AlertSeverity;
import com.fleetsync.entity.enums.AlertType;
import com.fleetsync.repository.ContractRepository;
import com.fleetsync.repository.VehicleRepository;
import com.fleetsync.service.AlertService.AlertRequest;
import com.fleetsync.service.AlertService.AlertTarget;

import lombok.RequiredArgsConstructor;

/**
 * Alertas de documentos por vencer (PRD-09 §7 DocumentExpiryJob): SOAT, revisión
 * técnica y seguro de los vehículos activos, y licencias de clientes con contratos
 * abiertos. Idempotente por tipo + entidad + fecha de vencimiento.
 */
@Service
@RequiredArgsConstructor
public class ExpiryAlertService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private record Document(String name, LocalDate expiry) {
    }

    private final VehicleRepository vehicleRepository;
    private final ContractRepository contractRepository;
    private final AlertService alertService;
    private final FleetsyncProperties properties;

    /** @return alertas nuevas para el vehículo (una por fecha de vencimiento) */
    @Transactional
    public int checkVehicle(UUID vehicleId, LocalDate today) {
        Vehicle vehicle = vehicleRepository.findById(vehicleId).orElseThrow();
        LocalDate limit = today.plusDays(properties.alerts().documentExpiryDays());
        int raised = 0;
        for (Document doc : List.of(
                new Document("SOAT", vehicle.getSoatExpiry()),
                new Document("Revisión técnica", vehicle.getTechnicalReviewExpiry()),
                new Document("Seguro", vehicle.getInsuranceExpiry()))) {
            if (doc.expiry() == null || doc.expiry().isAfter(limit)) {
                continue;
            }
            boolean expired = doc.expiry().isBefore(today);
            boolean created = alertService.raise(new AlertRequest(AlertType.DOCUMENTO_VEHICULO_POR_VENCER,
                    expired ? AlertSeverity.CRITICA : null,
                    doc.name() + " de " + vehicle.getPlate() + (expired ? " vencido el " : " vence el ")
                            + doc.expiry().format(DATE),
                    expired ? "Renueva el documento: el vehículo no debe circular ni alquilarse."
                            : "Programa la renovación antes del vencimiento.",
                    AlertTarget.vehicle(vehicleId), doc.expiry())).isPresent();
            if (created) {
                raised++;
            }
        }
        return raised;
    }

    /** Licencia del cliente de un contrato abierto por vencer (LICENCIA_CLIENTE_POR_VENCER). */
    @Transactional
    public boolean checkClientLicense(UUID contractId, LocalDate today) {
        Contract contract = contractRepository.findWithDetailsById(contractId).orElseThrow();
        Client client = contract.getClient();
        LocalDate expiry = client.getDriverLicenseExpiry();
        if (expiry == null || expiry.isAfter(today.plusDays(properties.alerts().documentExpiryDays()))) {
            return false;
        }
        boolean expired = expiry.isBefore(today);
        return alertService.raise(new AlertRequest(AlertType.LICENCIA_CLIENTE_POR_VENCER,
                expired ? AlertSeverity.ALTA : null,
                "Licencia de " + client.getFullName() + (expired ? " vencida el " : " vence el ") + expiry.format(DATE),
                "Contrato " + contract.getContractNumber() + " (" + contract.getVehicle().getPlate()
                        + "). Actualiza la licencia en Mi perfil.",
                AlertTarget.contract(contractId), expiry)).isPresent();
    }
}
