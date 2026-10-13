package com.fleetsync.mapper;

import org.springframework.stereotype.Component;

import com.fleetsync.dto.response.AuditLogResponse;
import com.fleetsync.entity.AuditLog;
import com.fleetsync.entity.UserAccount;

@Component
public class AuditLogMapper {

    /** Requiere el usuario cargado (consultas con {@code @EntityGraph("userAccount")}). */
    public AuditLogResponse toResponse(AuditLog log) {
        UserAccount user = log.getUserAccount();
        return new AuditLogResponse(
                log.getId(),
                log.getAction(),
                log.getEntityName(),
                log.getEntityId(),
                user != null ? user.getId() : null,
                user != null ? user.getEmail() : null,
                log.getOldValues(),
                log.getNewValues(),
                log.getIpAddress(),
                log.getCreatedAt());
    }
}
