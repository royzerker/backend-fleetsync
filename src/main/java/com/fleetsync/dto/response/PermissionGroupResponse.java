package com.fleetsync.dto.response;

import java.util.List;

/** Permisos agrupados por módulo para la matriz de la UI (PRD-01 HU-01-09). */
public record PermissionGroupResponse(String module, List<PermissionResponse> permissions) {
}
