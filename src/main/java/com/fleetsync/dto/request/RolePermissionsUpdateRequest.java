package com.fleetsync.dto.request;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record RolePermissionsUpdateRequest(@NotNull List<@NotBlank String> permissionCodes) {
}
