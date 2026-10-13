package com.fleetsync.service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.Pageable;

import com.fleetsync.dto.request.AuditLogFilter;
import com.fleetsync.dto.response.AuditLogResponse;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.entity.enums.AuditAction;

/**
 * Bitácora de auditoría (PRD-01 RN-01-12 y RN-01-13). Los métodos de registro
 * exigen una transacción activa: la auditoría se confirma o revierte junto con
 * la operación auditada. Nunca registrar contraseñas, hashes ni tokens.
 */
public interface AuditService {

    /** Registra la operación a nombre del usuario autenticado (o del sistema si no hay sesión). */
    void record(AuditAction action, String entityName, UUID entityId, Map<String, Object> oldValues,
            Map<String, Object> newValues);

    /** Registra la operación a nombre de un usuario explícito (login, registro, restablecimiento). */
    void recordAs(UUID actorUserId, AuditAction action, String entityName, UUID entityId,
            Map<String, Object> oldValues, Map<String, Object> newValues);

    PageResponse<AuditLogResponse> search(AuditLogFilter filter, Pageable pageable);

    /** Mapa ordenado de pares clave/valor que admite valores null, ej. {@code values("status", "ACTIVO")}. */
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
