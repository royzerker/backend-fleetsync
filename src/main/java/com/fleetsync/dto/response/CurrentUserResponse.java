package com.fleetsync.dto.response;

import java.util.List;
import java.util.UUID;

import com.fleetsync.entity.enums.RoleCode;

/**
 * Usuario autenticado con sus permisos (PRD-01 HU-01-05). Para CLIENTE incluye
 * {@code clientId} y si su perfil está completo (licencia vigente); para el
 * personal ambos son null.
 */
public record CurrentUserResponse(
        UUID id,
        String fullName,
        String email,
        RoleCode role,
        List<String> permissions,
        UUID clientId,
        Boolean profileComplete) {
}
