package com.fleetsync.dto.request;

import java.time.Instant;
import java.util.UUID;

import com.fleetsync.entity.enums.AuditAction;

public record AuditLogFilter(
        UUID userId,
        String entityName,
        UUID entityId,
        AuditAction action,
        Instant from,
        Instant to) {
}
