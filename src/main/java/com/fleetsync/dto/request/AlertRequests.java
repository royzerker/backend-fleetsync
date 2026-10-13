package com.fleetsync.dto.request;

import java.time.LocalDate;

import com.fleetsync.entity.enums.AlertSeverity;
import com.fleetsync.entity.enums.AlertStatus;
import com.fleetsync.entity.enums.AlertType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Requests de la bandeja de alertas (PRD-09 HU-09-03). */
public final class AlertRequests {

    private AlertRequests() {
    }

    /** Filtros opcionales; {@code from}/{@code to} se aplican sobre {@code triggerDate}. */
    public record AlertFilter(AlertStatus status, AlertType type, AlertSeverity severity, LocalDate from, LocalDate to) {
    }

    public record AlertDismissRequest(@NotBlank @Size(max = 200) String reason) {

        public AlertDismissRequest {
            reason = reason == null ? null : reason.trim();
        }
    }
}
