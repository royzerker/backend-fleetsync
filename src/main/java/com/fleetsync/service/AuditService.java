package com.fleetsync.service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.Pageable;

import com.fleetsync.dto.request.AuditLogFilter;
import com.fleetsync.dto.response.AuditLogResponse;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.entity.enums.AuditAction;

public interface AuditService {
    void record(AuditAction action, String entityName, UUID entityId, Map<String, Object> oldValues,
            Map<String, Object> newValues);

    void recordAs(UUID actorUserId, AuditAction action, String entityName, UUID entityId,
            Map<String, Object> oldValues, Map<String, Object> newValues);

    PageResponse<AuditLogResponse> search(AuditLogFilter filter, Pageable pageable);

    static Map<String, Object> values(Object... keyValues) {
        if (keyValues.length % 2 != 0) {
            throw new IllegalArgumentException("Se esperan pares clave/valor");
        }
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return map;
    }
}
