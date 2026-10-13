package com.fleetsync.service.impl;

import static com.fleetsync.service.AuditService.values;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.dto.request.UserCreateRequest;
import com.fleetsync.dto.request.UserUpdateRequest;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.dto.response.PasswordResetLinkResponse;
import com.fleetsync.dto.response.UserResponse;
import com.fleetsync.entity.PasswordResetToken;
import com.fleetsync.entity.UserAccount;
import com.fleetsync.entity.enums.AuditAction;
import com.fleetsync.entity.enums.RoleCode;
import com.fleetsync.exception.BusinessRuleException;
import com.fleetsync.exception.ConflictException;
import com.fleetsync.exception.ResourceNotFoundException;
import com.fleetsync.mapper.UserMapper;
import com.fleetsync.repository.PasswordResetTokenRepository;
import com.fleetsync.repository.RoleRepository;
import com.fleetsync.repository.UserAccountRepository;
import com.fleetsync.security.SecureTokens;
import com.fleetsync.service.AuditService;
import com.fleetsync.service.RefreshTokenService;
import com.fleetsync.service.UserService;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    public static final String INVALID_ROLE = "INVALID_ROLE";
    public static final String LAST_ADMIN = "LAST_ADMIN";
    public static final String CANNOT_DEACTIVATE_SELF = "CANNOT_DEACTIVATE_SELF";
    public static final String USER_INACTIVE = "USER_INACTIVE";

    private static final String USER_ENTITY = "user_account";

    private final UserAccountRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final RefreshTokenService refreshTokenService;
    private final AuditService auditService;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final FleetsyncProperties properties;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<UserResponse> list(RoleCode role, Boolean active, String query, Pageable pageable) {
        return PageResponse.from(userRepository.findAll(filter(role, active, query), pageable), userMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse get(UUID id) {
        return userMapper.toResponse(findUser(id));
    }

    @Override
    @Transactional
    public UserResponse create(UserCreateRequest request) {
        requireInternalRole(request.role());
        String email = AuthServiceImpl.normalizeEmail(request.email());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException(AuthServiceImpl.EMAIL_ALREADY_EXISTS,
                    "Ya existe una cuenta con ese correo electrónico.");
        }

        UserAccount user = new UserAccount();
        user.setRole(roleRepository.findByCode(request.role()).orElseThrow());
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setFullName(request.fullName().trim());
        user.setPhone(blankToNull(request.phone()));
        userRepository.save(user);

        auditService.record(AuditAction.CREATE, USER_ENTITY, user.getId(), null, snapshot(user));
        return userMapper.toResponse(user);
    }

    @Override
    @Transactional
    public UserResponse update(UUID id, UserUpdateRequest request) {
        UserAccount user = findUser(id);
        RoleCode currentRole = user.getRole().getCode();
        if (currentRole == RoleCode.CLIENTE || request.role() == RoleCode.CLIENTE) {
            throw invalidRole();
        }
        if (currentRole == RoleCode.ADMINISTRADOR && request.role() != RoleCode.ADMINISTRADOR) {
            requireAnotherActiveAdmin(user);
        }

        var before = snapshot(user);
        user.setFullName(request.fullName().trim());
        user.setPhone(blankToNull(request.phone()));
        if (request.role() != currentRole) {
            user.setRole(roleRepository.findByCode(request.role()).orElseThrow());
        }
        auditService.record(AuditAction.UPDATE, USER_ENTITY, user.getId(), before, snapshot(user));
        return userMapper.toResponse(user);
    }

    @Override
    @Transactional
    public UserResponse setActive(UUID id, boolean active, UUID actorId) {
        UserAccount user = findUser(id);
        if (user.isActive() == active) {
            return userMapper.toResponse(user);
        }
        if (!active) {
            if (user.getId().equals(actorId)) {
                throw new BusinessRuleException(CANNOT_DEACTIVATE_SELF, "No puedes desactivar tu propia cuenta.");
            }
            if (user.getRole().getCode() == RoleCode.ADMINISTRADOR) {
                requireAnotherActiveAdmin(user);
            }
        }

        user.setActive(active);
        if (!active) {
            refreshTokenService.revokeAll(user);
        }
        auditService.record(AuditAction.STATUS_CHANGE, USER_ENTITY, user.getId(), values("active", !active),
                values("active", active));
        return userMapper.toResponse(user);
    }

    @Override
    @Transactional
    public PasswordResetLinkResponse createPasswordResetLink(UUID id) {
        UserAccount user = findUser(id);
        if (!user.isActive()) {
            throw new BusinessRuleException(USER_INACTIVE, "El usuario está desactivado. Actívalo antes de generar el enlace.");
        }
        Instant now = Instant.now(clock);
        passwordResetTokenRepository.invalidateUnusedByUser(user, now);

        String rawToken = SecureTokens.newToken();
        PasswordResetToken token = new PasswordResetToken();
        token.setUserAccount(user);
        token.setTokenHash(SecureTokens.sha256Hex(rawToken));
        token.setExpiresAt(now.plus(properties.passwordResetTokenTtl()));
        passwordResetTokenRepository.save(token);

        auditService.record(AuditAction.UPDATE, USER_ENTITY, user.getId(), null,
                values("passwordResetLinkGenerated", true));
        String url = properties.frontendUrl().replaceAll("/+$", "") + "/reset-password?token=" + rawToken;
        return new PasswordResetLinkResponse(url, token.getExpiresAt());
    }

    // ------------------------------------------------------------------ utilidades

    private UserAccount findUser(UUID id) {
        return userRepository.findWithRoleById(id).orElseThrow(() -> ResourceNotFoundException.of("Usuario", id));
    }

    /** RN-01-11: siempre debe quedar al menos un ADMINISTRADOR activo. */
    private void requireAnotherActiveAdmin(UserAccount admin) {
        long activeAdmins = userRepository.countByRoleCodeAndActiveTrue(RoleCode.ADMINISTRADOR);
        if (admin.isActive() && activeAdmins <= 1) {
            throw new BusinessRuleException(LAST_ADMIN, "Debe existir al menos un administrador activo.");
        }
    }

    private static void requireInternalRole(RoleCode role) {
        if (role == RoleCode.CLIENTE) {
            throw invalidRole();
        }
    }

    private static BusinessRuleException invalidRole() {
        return new BusinessRuleException(INVALID_ROLE,
                "Los usuarios internos solo pueden tener rol ADMINISTRADOR, OPERADOR o FINANZAS.");
    }

    private static Map<String, Object> snapshot(UserAccount user) {
        return values("email", user.getEmail(), "fullName", user.getFullName(), "phone", user.getPhone(),
                "role", user.getRole().getCode(), "active", user.isActive());
    }

    private static Specification<UserAccount> filter(RoleCode role, Boolean active, String query) {
        return (root, criteriaQuery, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            var roleCode = root.get("role").get("code");
            predicates.add(role != null ? cb.equal(roleCode, role) : cb.notEqual(roleCode, RoleCode.CLIENTE));
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            if (query != null && !query.isBlank()) {
                String like = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("fullName")), like),
                        cb.like(cb.lower(root.get("email")), like)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
