package com.fleetsync.mapper;

import org.springframework.stereotype.Component;

import com.fleetsync.dto.response.AlertResponses.AlertLink;
import com.fleetsync.dto.response.AlertResponses.AlertResponse;
import com.fleetsync.dto.response.AlertResponses.NotificationMessage;
import com.fleetsync.dto.response.AlertResponses.NotificationResponse;
import com.fleetsync.entity.Alert;
import com.fleetsync.entity.AlertNotification;

/**
 * Conversión de alertas y notificaciones. Los ids de las entidades referenciadas
 * se leen del proxy sin inicializarlo (no genera consultas extra).
 */
@Component
public class AlertMapper {

    public AlertResponse toResponse(Alert alert) {
        return new AlertResponse(
                alert.getId(),
                alert.getAlertType(),
                alert.getSeverity(),
                alert.getTitle(),
                alert.getMessage(),
                link(alert),
                alert.getTriggerDate(),
                alert.getStatus(),
                alert.getResolvedBy() != null ? alert.getResolvedBy().getFullName() : null,
                alert.getResolvedAt(),
                alert.getCreatedAt());
    }

    /** Requiere la alerta cargada ({@code @EntityGraph("alert")}). */
    public NotificationResponse toResponse(AlertNotification notification) {
        Alert alert = notification.getAlert();
        return new NotificationResponse(
                notification.getId(),
                alert.getId(),
                alert.getAlertType(),
                alert.getSeverity(),
                alert.getTitle(),
                alert.getMessage(),
                link(alert),
                notification.getCreatedAt(),
                notification.getReadAt());
    }

    public NotificationMessage toMessage(AlertNotification notification) {
        Alert alert = notification.getAlert();
        return new NotificationMessage(
                NotificationMessage.TYPE,
                notification.getId(),
                alert.getId(),
                alert.getAlertType(),
                alert.getSeverity(),
                alert.getTitle(),
                alert.getMessage(),
                link(alert),
                alert.getCreatedAt());
    }

    /** Entidad principal (RN-09-05); null si la alerta no referencia ninguna. */
    public AlertLink link(Alert alert) {
        if (alert.getInvoice() != null) {
            return new AlertLink("invoice", alert.getInvoice().getId());
        }
        if (alert.getContract() != null) {
            return new AlertLink("contract", alert.getContract().getId());
        }
        if (alert.getMaintenanceRecord() != null) {
            return new AlertLink("maintenance", alert.getMaintenanceRecord().getId());
        }
        if (alert.getSlaComplianceRecord() != null) {
            return new AlertLink("sla", alert.getSlaComplianceRecord().getId());
        }
        if (alert.getVehicle() != null) {
            return new AlertLink("vehicle", alert.getVehicle().getId());
        }
        return null;
    }
}
