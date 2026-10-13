package com.fleetsync.service.impl;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.fleetsync.dto.request.UserCreateRequest;
import com.fleetsync.dto.request.UserUpdateRequest;
import com.fleetsync.entity.Role;
import com.fleetsync.entity.UserAccount;
import com.fleetsync.entity.enums.RoleCode;
import com.fleetsync.exception.BusinessRuleException;
import com.fleetsync.repository.UserAccountRepository;
import com.fleetsync.service.AuditService;
import com.fleetsync.service.RefreshTokenService;

/** Reglas de PRD-01 HU-01-07 y RN-01-11. */
@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    @Mock
    private UserAccountRepository userRepository;

    @Mock
    private RefreshTokenService refreshTokenService;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private UserServiceImpl userService;

    @Test
    void setActive_deactivatingSelf_isRejected() {
        UserAccount admin = user(RoleCode.ADMINISTRADOR);
        when(userRepository.findWithRoleById(admin.getId())).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> userService.setActive(admin.getId(), false, admin.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", UserServiceImpl.CANNOT_DEACTIVATE_SELF);
        verify(refreshTokenService, never()).revokeAll(any());
    }

    @Test
    void setActive_deactivatingLastAdmin_isRejected() {
        UserAccount admin = user(RoleCode.ADMINISTRADOR);
        when(userRepository.findWithRoleById(admin.getId())).thenReturn(Optional.of(admin));
        when(userRepository.countByRoleCodeAndActiveTrue(RoleCode.ADMINISTRADOR)).thenReturn(1L);

        assertThatThrownBy(() -> userService.setActive(admin.getId(), false, UUID.randomUUID()))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", UserServiceImpl.LAST_ADMIN);
    }

    @Test
    void update_demotingLastAdmin_isRejected() {
        UserAccount admin = user(RoleCode.ADMINISTRADOR);
        when(userRepository.findWithRoleById(admin.getId())).thenReturn(Optional.of(admin));
        when(userRepository.countByRoleCodeAndActiveTrue(RoleCode.ADMINISTRADOR)).thenReturn(1L);

        assertThatThrownBy(() -> userService.update(admin.getId(),
                new UserUpdateRequest("Admin", null, RoleCode.OPERADOR)))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", UserServiceImpl.LAST_ADMIN);
    }

    @Test
    void create_withClientRole_isRejected() {
        assertThatThrownBy(() -> userService.create(
                new UserCreateRequest("Cliente", "cliente@mail.com", null, RoleCode.CLIENTE, "Clave2026")))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", UserServiceImpl.INVALID_ROLE);
    }

    private static UserAccount user(RoleCode code) {
        Role role = new Role();
        role.setCode(code);
        UserAccount user = new UserAccount();
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        user.setRole(role);
        user.setEmail(code.name().toLowerCase() + "@fleetsync.com");
        user.setFullName(code.name());
        return user;
    }
}
