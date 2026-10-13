package com.fleetsync.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.fleetsync.entity.UserAccount;
import com.fleetsync.entity.enums.RoleCode;

public interface UserAccountRepository extends JpaRepository<UserAccount, UUID>, JpaSpecificationExecutor<UserAccount> {

    Optional<UserAccount> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    @EntityGraph(attributePaths = "role")
    Optional<UserAccount> findWithRoleById(UUID id);

    @EntityGraph(attributePaths = "role")
    Optional<UserAccount> findWithRoleByEmailIgnoreCase(String email);

    long countByRoleCodeAndActiveTrue(RoleCode roleCode);

    /** Destinatarios de alertas por rol (PRD-09 §6.1). */
    List<UserAccount> findByRoleCodeInAndActiveTrue(Collection<RoleCode> roleCodes);

    @Override
    @EntityGraph(attributePaths = "role")
    Page<UserAccount> findAll(Specification<UserAccount> spec, Pageable pageable);
}
