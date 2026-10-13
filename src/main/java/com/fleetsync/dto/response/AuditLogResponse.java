package com.fleetsync.dto.response;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.fleetsync.entity.enums.AuditAction;

public record AuditLogResponse(
        UUID id,
        AuditAction action,
        String entityName,
        UUID entityId,
        UUID userId,
        String userEmail,
        Map<String, Object> oldValues,
        Map<String, Object> newValues,
        String ipAddress,
        Instant createdAt) {
}
