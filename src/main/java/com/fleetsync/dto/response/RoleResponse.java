package com.fleetsync.dto.response;

import java.util.List;
import java.util.UUID;

import com.fleetsync.entity.enums.RoleCode;

public record RoleResponse(
        UUID id,
        RoleCode code,
        String name,
        String description,
        boolean editable,
        List<String> permissions) {
}
