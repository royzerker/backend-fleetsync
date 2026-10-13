package com.fleetsync.dto.request;

import java.time.Instant;
import java.util.UUID;

import com.fleetsync.entity.enums.AuditAction;

/** Filtros de la consulta de auditoría (PRD-01 HU-01-10). Todos opcionales. */
public record AuditLogFilter(
        UUID userId,
        String entityName,
        UUID entityId,
        AuditAction action,
        Instant from,
        Instant to) {
}
