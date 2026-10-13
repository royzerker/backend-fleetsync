package com.fleetsync.dto.request;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Reemplazo total de los permisos de un rol (PRD-01 HU-01-09). */
public record RolePermissionsUpdateRequest(@NotNull List<@NotBlank String> permissionCodes) {
}
