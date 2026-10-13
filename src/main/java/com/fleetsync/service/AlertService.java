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

public interface AlertService {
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

    record AlertRequest(AlertType type, AlertSeverity severity, String title, String message, AlertTarget target,
            LocalDate triggerDate) {
    }

    Optional<UUID> raise(AlertRequest request);

    int resolveAutomatically(Set<AlertType> types, AlertTarget target);

    PageResponse<AlertResponse> search(AlertFilter filter, Pageable pageable);

    AlertResponse get(UUID id);

    AlertResponse markRead(UUID id);

    AlertResponse resolve(UUID id);

    AlertResponse dismiss(UUID id, String reason);
}
