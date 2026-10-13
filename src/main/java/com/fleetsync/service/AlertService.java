package com.fleetsync.service;

import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Pageable;

import com.fleetsync.dto.request.AlertRequests.AlertFilter;
import com.fleetsync.dto.response.AlertResponses.AlertResponse;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.entity.enums.AlertSeverity;
import com.fleetsync.entity.enums.AlertType;

/**
 * Alertas operativas (PRD-09). Los jobs y los services de cada módulo generan
 * alertas con {@link #raise} y las cierran con {@link #resolveAutomatically}.
 */
public interface AlertService {

    /** Entidad principal de la alerta (RN-09-05): como máximo una referencia. */
    record AlertTarget(UUID vehicleId, UUID contractId, UUID invoiceId, UUID maintenanceRecordId,
            UUID slaComplianceRecordId) {

        public static AlertTarget vehicle(UUID id) {
            return new AlertTarget(id, null, null, null, null);
        }

        public static AlertTarget contract(UUID id) {
            return new AlertTarget(null, id, null, null, null);
        }

        public static AlertTarget invoice(UUID id) {
            return new AlertTarget(null, null, id, null, null);
        }

        public static AlertTarget maintenance(UUID id) {
            return new AlertTarget(null, null, null, id, null);
        }

        public static AlertTarget sla(UUID id) {
            return new AlertTarget(null, null, null, null, id);
        }
    }

    /**
     * @param severity null = severidad por defecto del tipo (RN-09-01)
     * @param title debe incluir el identificador legible (placa, N° contrato, N° factura)
     */
    record AlertRequest(AlertType type, AlertSeverity severity, String title, String message, AlertTarget target,
            LocalDate triggerDate) {
    }

    /**
     * Crea la alerta y una notificación IN_APP por destinatario (§6.1) si no existe
     * otra ABIERTA o LEIDA del mismo tipo, entidad y fecha (HU-09-01). Requiere una
     * transacción activa: las notificaciones se publican después del commit.
     *
     * @return id de la alerta creada, o vacío si ya existía (idempotencia)
     */
    Optional<UUID> raise(AlertRequest request);

    /**
     * Resuelve por el sistema las alertas abiertas o leídas de esos tipos sobre la
     * entidad indicada (RN-09-04), ej. al pagar una factura.
     *
     * @return cantidad de alertas resueltas
     */
    int resolveAutomatically(Set<AlertType> types, AlertTarget target);

    PageResponse<AlertResponse> search(AlertFilter filter, Pageable pageable);

    AlertResponse get(UUID id);

    AlertResponse markRead(UUID id);

    AlertResponse resolve(UUID id);

    AlertResponse dismiss(UUID id, String reason);
}
