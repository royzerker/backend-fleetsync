package com.fleetsync.service.impl;

import static com.fleetsync.service.AuditService.values;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.fleetsync.dto.request.RolePermissionsUpdateRequest;
import com.fleetsync.dto.response.PermissionGroupResponse;
import com.fleetsync.dto.response.PermissionResponse;
import com.fleetsync.dto.response.RoleResponse;
import com.fleetsync.entity.Permission;
import com.fleetsync.entity.Role;
import com.fleetsync.entity.enums.AuditAction;
import com.fleetsync.entity.enums.RoleCode;
import com.fleetsync.exception.BusinessRuleException;
import com.fleetsync.exception.ResourceNotFoundException;
import com.fleetsync.mapper.RoleMapper;
import com.fleetsync.repository.PermissionRepository;
import com.fleetsync.repository.RoleRepository;
import com.fleetsync.security.PermissionCacheService;
import com.fleetsync.security.PermissionCatalog;
import com.fleetsync.service.AuditService;
import com.fleetsync.service.RoleService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class RoleServiceImpl implements RoleService {

    public static final String ADMIN_ROLE_IMMUTABLE = "ADMIN_ROLE_IMMUTABLE";
    public static final String UNKNOWN_PERMISSION = "UNKNOWN_PERMISSION";

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final PermissionCacheService permissionCacheService;
    private final AuditService auditService;
    private final RoleMapper roleMapper;

    @Override
    @Transactional(readOnly = true)
    public List<RoleResponse> listRoles() {
        return roleRepository.findAllByOrderByCodeAsc().stream().map(roleMapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PermissionGroupResponse> listPermissionsByModule() {
        Map<String, List<PermissionResponse>> byModule = permissionRepository.findAllByOrderByModuleAscCodeAsc()
                .stream()
                .sorted(Comparator.comparingInt(RoleServiceImpl::moduleOrder))
                .collect(Collectors.groupingBy(Permission::getModule, LinkedHashMap::new,
                        Collectors.mapping(roleMapper::toResponse, Collectors.toList())));
        return byModule.entrySet().stream()
                .map(entry -> new PermissionGroupResponse(entry.getKey(), entry.getValue()))
                .toList();
    }

    @Override
    @Transactional
    public RoleResponse updatePermissions(UUID roleId, RolePermissionsUpdateRequest request) {
        Role role = roleRepository.findWithPermissionsById(roleId)
                .orElseThrow(() -> ResourceNotFoundException.of("Rol", roleId));
        if (role.getCode() == RoleCode.ADMINISTRADOR) {
            throw new BusinessRuleException(ADMIN_ROLE_IMMUTABLE,
                    "Los permisos del rol ADMINISTRADOR no se pueden modificar.");
        }

        Set<String> requested = request.permissionCodes().stream().map(String::trim)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        List<Permission> permissions = permissionRepository.findByCodeIn(requested);
        if (permissions.size() != requested.size()) {
            Set<String> found = permissions.stream().map(Permission::getCode).collect(Collectors.toSet());
            requested.removeAll(found);
            throw new BusinessRuleException(UNKNOWN_PERMISSION, "Permisos inexistentes: " + String.join(", ", requested));
        }

        List<String> before = sortedCodes(role.getPermissions());
        role.getPermissions().clear();
        role.getPermissions().addAll(permissions);
        List<String> after = sortedCodes(role.getPermissions());

        auditService.record(AuditAction.UPDATE, "role", role.getId(), values("permissions", before),
                values("permissions", after));
        evictCacheAfterCommit(role.getCode());
        return roleMapper.toResponse(role);
    }

    /** Se invalida tras el commit para que ninguna petición vuelva a cachear los permisos anteriores. */
    private void evictCacheAfterCommit(RoleCode roleCode) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                permissionCacheService.evict(roleCode);
            }
        });
    }

    private static List<String> sortedCodes(Set<Permission> permissions) {
        return permissions.stream().map(Permission::getCode).sorted().toList();
    }

    private static int moduleOrder(Permission permission) {
        try {
            return PermissionCatalog.Module.valueOf(permission.getModule()).ordinal();
        } catch (IllegalArgumentException ex) {
            return Integer.MAX_VALUE;
        }
    }
}
