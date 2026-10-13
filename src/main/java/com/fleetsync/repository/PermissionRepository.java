package com.fleetsync.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.fleetsync.entity.Permission;
import com.fleetsync.entity.enums.RoleCode;

public interface PermissionRepository extends JpaRepository<Permission, UUID> {

    Optional<Permission> findByCode(String code);

    List<Permission> findByCodeIn(Collection<String> codes);

    List<Permission> findAllByOrderByModuleAscCodeAsc();

    @Query("select p.code from Role r join r.permissions p where r.code = :roleCode order by p.code")
    List<String> findCodesByRoleCode(RoleCode roleCode);
}
