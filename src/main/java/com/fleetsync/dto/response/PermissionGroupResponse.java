package com.fleetsync.dto.response;

import java.util.List;

public record PermissionGroupResponse(String module, List<PermissionResponse> permissions) {
}
