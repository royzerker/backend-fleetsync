package com.fleetsync.service;

import java.util.List;
import java.util.UUID;

import com.fleetsync.dto.request.RolePermissionsUpdateRequest;
import com.fleetsync.dto.response.PermissionGroupResponse;
import com.fleetsync.dto.response.RoleResponse;

public interface RoleService {
    List<RoleResponse> listRoles();

    List<PermissionGroupResponse> listPermissionsByModule();

    RoleResponse updatePermissions(UUID roleId, RolePermissionsUpdateRequest request);
}
