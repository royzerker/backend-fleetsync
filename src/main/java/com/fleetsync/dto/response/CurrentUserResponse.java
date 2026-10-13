package com.fleetsync.dto.response;

import java.util.List;
import java.util.UUID;

import com.fleetsync.entity.enums.RoleCode;

public record CurrentUserResponse(
        UUID id,
        String fullName,
        String email,
        RoleCode role,
        List<String> permissions,
        UUID clientId,
        Boolean profileComplete) {
}
