package com.fleetsync.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.fleetsync.entity.enums.RoleCode;

public record UserResponse(
        UUID id,
        String email,
        String fullName,
        String phone,
        RoleCode role,
        boolean active,
        Instant lastLoginAt,
        Instant createdAt) {
}
