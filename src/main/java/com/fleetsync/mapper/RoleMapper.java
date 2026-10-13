package com.fleetsync.mapper;

import java.util.Comparator;

import org.springframework.stereotype.Component;

import com.fleetsync.dto.response.PermissionResponse;
import com.fleetsync.dto.response.RoleResponse;
import com.fleetsync.entity.Permission;
import com.fleetsync.entity.Role;
import com.fleetsync.entity.enums.RoleCode;

@Component
public class RoleMapper {

    /** Requiere los permisos cargados (usar consultas con {@code @EntityGraph("permissions")}). */
    public RoleResponse toResponse(Role role) {
        return new RoleResponse(
                role.getId(),
                role.getCode(),
                role.getName(),
                role.getDescription(),
                role.getCode() != RoleCode.ADMINISTRADOR,
                role.getPermissions().stream().map(Permission::getCode).sorted(Comparator.naturalOrder()).toList());
    }

    public PermissionResponse toResponse(Permission permission) {
        return new PermissionResponse(permission.getCode(), permission.getName(), permission.getModule(),
                permission.getDescription());
    }
}
