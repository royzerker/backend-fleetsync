package com.fleetsync.security;

import java.util.List;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import com.fleetsync.config.RedisConfig.CacheNames;
import com.fleetsync.entity.enums.RoleCode;
import com.fleetsync.repository.PermissionRepository;

import lombok.RequiredArgsConstructor;

/**
 * Permisos por rol con caché en Redis ({@code fleetsync:perm-role::<rol>}, TTL 10 min).
 * Se invalida al cambiar los permisos de un rol (PRD-01 HU-01-09).
 */
@Service
@RequiredArgsConstructor
public class PermissionCacheService {

    private final PermissionRepository permissionRepository;

    @Cacheable(cacheNames = CacheNames.ROLE_PERMISSIONS, key = "#roleCode.name()")
    public List<String> permissionsOf(RoleCode roleCode) {
        return permissionRepository.findCodesByRoleCode(roleCode);
    }

    @CacheEvict(cacheNames = CacheNames.ROLE_PERMISSIONS, key = "#roleCode.name()")
    public void evict(RoleCode roleCode) {
        // La anotación hace el trabajo.
    }
}
