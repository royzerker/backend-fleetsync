package com.fleetsync.config.seed;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.entity.Permission;
import com.fleetsync.entity.Role;
import com.fleetsync.entity.enums.RoleCode;
import com.fleetsync.repository.PermissionRepository;
import com.fleetsync.repository.RoleRepository;
import com.fleetsync.security.PermissionCatalog;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Roles, permisos y matriz rol × permiso (todos los perfiles).
 * <p>
 * Respeta los cambios hechos por el administrador desde la UI (PRD-01 HU-01-09):
 * la matriz por defecto solo se aplica a roles recién creados y a permisos
 * recién agregados al catálogo. ADMINISTRADOR siempre queda con todos.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SecuritySeeder {

    private static final Map<RoleCode, String[]> ROLE_INFO = Map.of(
            RoleCode.ADMINISTRADOR, new String[] { "Administrador",
                    "Acceso total: flota, usuarios, contratos, pagos y reportes" },
            RoleCode.OPERADOR, new String[] { "Operador",
                    "Monitoreo de flota, contratos, entregas y devoluciones" },
            RoleCode.FINANZAS, new String[] { "Finanzas",
                    "Facturación, registro de pagos y reportes financieros" },
            RoleCode.CLIENTE, new String[] { "Cliente",
                    "Autoservicio: catálogo, solicitudes y consulta de sus contratos" });

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;

    @Transactional
    public void seed() {
        Map<RoleCode, Role> roles = new EnumMap<>(RoleCode.class);
        List<RoleCode> newRoles = new ArrayList<>();
        for (RoleCode code : RoleCode.values()) {
            roles.put(code, roleRepository.findByCode(code).orElseGet(() -> {
                newRoles.add(code);
                return roleRepository.save(newRole(code));
            }));
        }

        Map<PermissionCatalog, Permission> permissions = new EnumMap<>(PermissionCatalog.class);
        List<PermissionCatalog> newPermissions = new ArrayList<>();
        for (PermissionCatalog entry : PermissionCatalog.values()) {
            Permission permission = permissionRepository.findByCode(entry.code()).orElseGet(() -> {
                newPermissions.add(entry);
                Permission created = new Permission();
                created.setCode(entry.code());
                return created;
            });
            permission.setName(entry.displayName());
            permission.setModule(entry.module().name());
            permission.setDescription(entry.description());
            permissions.put(entry, permissionRepository.save(permission));
        }

        roles.forEach((code, role) -> {
            boolean roleIsNew = newRoles.contains(code);
            permissions.forEach((entry, permission) -> {
                boolean applyDefault = code == RoleCode.ADMINISTRADOR || roleIsNew || newPermissions.contains(entry);
                if (applyDefault && entry.isDefaultFor(code)) {
                    role.getPermissions().add(permission);
                }
            });
        });

        if (!newRoles.isEmpty() || !newPermissions.isEmpty()) {
            log.info("Seguridad sembrada: {} roles nuevos, {} permisos nuevos", newRoles.size(), newPermissions.size());
        }
    }

    private static Role newRole(RoleCode code) {
        Role role = new Role();
        role.setCode(code);
        role.setName(ROLE_INFO.get(code)[0]);
        role.setDescription(ROLE_INFO.get(code)[1]);
        return role;
    }
}
