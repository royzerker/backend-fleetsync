package com.fleetsync.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fleetsync.dto.request.RolePermissionsUpdateRequest;
import com.fleetsync.dto.response.PermissionGroupResponse;
import com.fleetsync.dto.response.RoleResponse;
import com.fleetsync.service.RoleService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Roles y permisos (PRD-01 HU-01-09). */
@Tag(name = "Roles y permisos")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class RoleController {

    private final RoleService roleService;

    @Operation(summary = "Listar roles con sus permisos", description = "Permiso: role.read.")
    @PreAuthorize("hasAuthority('role.read')")
    @GetMapping("/roles")
    public List<RoleResponse> listRoles() {
        return roleService.listRoles();
    }

    @Operation(summary = "Catálogo de permisos agrupado por módulo", description = "Permiso: role.read.")
    @PreAuthorize("hasAuthority('role.read')")
    @GetMapping("/permissions")
    public List<PermissionGroupResponse> listPermissions() {
        return roleService.listPermissionsByModule();
    }

    @Operation(summary = "Reemplazar los permisos de un rol",
            description = "Permiso: role.update. El rol ADMINISTRADOR no se puede modificar.")
    @PreAuthorize("hasAuthority('role.update')")
    @PutMapping("/roles/{id}/permissions")
    public RoleResponse updatePermissions(@PathVariable UUID id,
            @Valid @RequestBody RolePermissionsUpdateRequest request) {
        return roleService.updatePermissions(id, request);
    }
}
