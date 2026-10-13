package com.fleetsync.service.impl;

import static com.fleetsync.service.AuditService.values;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.dto.request.ChangePasswordRequest;
import com.fleetsync.dto.request.LoginRequest;
import com.fleetsync.dto.request.RefreshTokenRequest;
import com.fleetsync.dto.request.RegisterRequest;
import com.fleetsync.dto.request.ResetPasswordRequest;
import com.fleetsync.dto.response.AuthResponse;
import com.fleetsync.dto.response.CurrentUserResponse;
import com.fleetsync.entity.Client;
import com.fleetsync.entity.PasswordResetToken;
import com.fleetsync.entity.UserAccount;
import com.fleetsync.entity.enums.AuditAction;
import com.fleetsync.entity.enums.ClientType;
import com.fleetsync.entity.enums.DocumentType;
import com.fleetsync.entity.enums.RoleCode;
import com.fleetsync.exception.BusinessRuleException;
import com.fleetsync.exception.ConflictException;
import com.fleetsync.exception.UnauthorizedException;
import com.fleetsync.repository.ClientRepository;
import com.fleetsync.repository.PasswordResetTokenRepository;
import com.fleetsync.repository.RoleRepository;
import com.fleetsync.repository.UserAccountRepository;
import com.fleetsync.security.JwtService;
import com.fleetsync.security.JwtService.IssuedToken;
import com.fleetsync.security.LoginAttemptService;
import com.fleetsync.security.PermissionCacheService;
import com.fleetsync.security.SecureTokens;
import com.fleetsync.security.TokenDenylistService;
import com.fleetsync.security.UserPrincipal;
import com.fleetsync.service.AuditService;
import com.fleetsync.service.AuthService;
import com.fleetsync.service.RefreshTokenService;
import com.fleetsync.service.RefreshTokenService.Rotation;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class AuthServiceImpl implements AuthService {

    public static final String INVALID_CREDENTIALS = "INVALID_CREDENTIALS";
    public static final String EMAIL_ALREADY_EXISTS = "EMAIL_ALREADY_EXISTS";
    public static final String DOCUMENT_ALREADY_EXISTS = "DOCUMENT_ALREADY_EXISTS";
    public static final String INVALID_CURRENT_PASSWORD = "INVALID_CURRENT_PASSWORD";
    public static final String PASSWORD_UNCHANGED = "PASSWORD_UNCHANGED";
    public static final String INVALID_RESET_TOKEN = "INVALID_RESET_TOKEN";

    private static final String USER_ENTITY = "user_account";

    private final UserAccountRepository userRepository;
    private final RoleRepository roleRepository;
    private final ClientRepository clientRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final RefreshTokenService refreshTokenService;
    private final JwtService jwtService;
    private final TokenDenylistService denylistService;
    private final LoginAttemptService loginAttemptService;
    private final PermissionCacheService permissionCacheService;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final Clock clock;

    /** Hash ficticio para que un correo inexistente tarde lo mismo que una contraseña incorrecta. */
    private final String dummyPasswordHash;

    public AuthServiceImpl(UserAccountRepository userRepository, RoleRepository roleRepository,
            ClientRepository clientRepository, PasswordResetTokenRepository passwordResetTokenRepository,
            RefreshTokenService refreshTokenService, JwtService jwtService, TokenDenylistService denylistService,
            LoginAttemptService loginAttemptService, PermissionCacheService permissionCacheService,
            PasswordEncoder passwordEncoder, AuditService auditService, Clock clock) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.clientRepository = clientRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.refreshTokenService = refreshTokenService;
        this.jwtService = jwtService;
        this.denylistService = denylistService;
        this.loginAttemptService = loginAttemptService;
        this.permissionCacheService = permissionCacheService;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.clock = clock;
        this.dummyPasswordHash = passwordEncoder.encode("dummy-password-for-timing-1");
    }

    // ------------------------------------------------------------------ registro

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        String documentNumber = request.documentNumber().trim().toUpperCase(Locale.ROOT);

        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw emailAlreadyExists();
        }
        Client client = clientRepository.findByDocumentTypeAndDocumentNumber(request.documentType(), documentNumber)
                .map(existing -> linkableClient(existing, email))
                .orElseGet(() -> newClient(request, email, documentNumber));

        UserAccount user = new UserAccount();
        user.setRole(roleRepository.findByCode(RoleCode.CLIENTE).orElseThrow());
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setFullName(request.fullName().trim());
        user.setPhone(blankToNull(request.phone()));
        user.setLastLoginAt(Instant.now(clock));
        userRepository.save(user);

        client.setUserAccount(user);
        clientRepository.save(client);

        auditService.recordAs(user.getId(), AuditAction.CREATE, USER_ENTITY, user.getId(), null,
                values("email", email, "role", RoleCode.CLIENTE, "clientId", client.getId()));
        return issueSession(user);
    }

    /** Un cliente registrado por el personal (sin cuenta) se vincula si el correo coincide (HU-01-01). */
    private Client linkableClient(Client existing, String email) {
        if (existing.getUserAccount() != null || !existing.getEmail().equalsIgnoreCase(email)) {
            throw new ConflictException(DOCUMENT_ALREADY_EXISTS, "Ya existe una cuenta con ese documento.");
        }
        return existing;
    }

    private Client newClient(RegisterRequest request, String email, String documentNumber) {
        if (clientRepository.findByEmailIgnoreCase(email).isPresent()) {
            throw emailAlreadyExists();
        }
        Client client = new Client();
        client.setClientType(request.documentType() == DocumentType.RUC ? ClientType.EMPRESA : ClientType.PERSONA);
        client.setDocumentType(request.documentType());
        client.setDocumentNumber(documentNumber);
        client.setFullName(request.fullName().trim());
        client.setEmail(email);
        client.setPhone(blankToNull(request.phone()));
        return client;
    }

    // ------------------------------------------------------------------ login y sesión

    @Override
    @Transactional
    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        loginAttemptService.checkNotLocked(email);

        UserAccount user = userRepository.findWithRoleByEmailIgnoreCase(email).orElse(null);
        boolean passwordMatches = passwordEncoder.matches(request.password(),
                user != null ? user.getPasswordHash() : dummyPasswordHash);

        if (user == null || !passwordMatches || !user.isActive()) {
            loginAttemptService.recordFailure(email);
            log.info("Intento de login fallido");
            throw new UnauthorizedException(INVALID_CREDENTIALS, "Credenciales inválidas.");
        }

        loginAttemptService.reset(email);
        user.setLastLoginAt(Instant.now(clock));
        auditService.recordAs(user.getId(), AuditAction.LOGIN, USER_ENTITY, user.getId(), null, null);
        return issueSession(user);
    }

    @Override
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public AuthResponse refresh(RefreshTokenRequest request) {
        Rotation rotation = refreshTokenService.rotate(request.refreshToken());
        UserAccount user = userRepository.findWithRoleById(rotation.user().getId()).orElseThrow();
        IssuedToken accessToken = jwtService.issueAccessToken(user);
        return AuthResponse.bearer(accessToken.value(), rotation.newRefreshToken(), accessToken.expiresInSeconds(),
                toCurrentUser(user));
    }

    @Override
    @Transactional
    public void logout(UserPrincipal principal, RefreshTokenRequest request) {
        UserAccount user = userRepository.getReferenceById(principal.id());
        refreshTokenService.revoke(request.refreshToken(), user);
        denylistService.deny(principal.tokenJti(), principal.tokenExpiresAt());
        auditService.record(AuditAction.LOGOUT, USER_ENTITY, principal.id(), null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public CurrentUserResponse currentUser(UserPrincipal principal) {
        UserAccount user = userRepository.findWithRoleById(principal.id())
                .orElseThrow(() -> new UnauthorizedException("UNAUTHORIZED", "La sesión no es válida."));
        return toCurrentUser(user);
    }

    // ------------------------------------------------------------------ contraseñas

    @Override
    @Transactional
    public AuthResponse changePassword(UserPrincipal principal, ChangePasswordRequest request) {
        UserAccount user = userRepository.findWithRoleById(principal.id()).orElseThrow();
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BusinessRuleException(INVALID_CURRENT_PASSWORD, "La contraseña actual no es correcta.");
        }
        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new BusinessRuleException(PASSWORD_UNCHANGED, "La nueva contraseña debe ser distinta de la actual.");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        refreshTokenService.revokeAll(user);
        denylistService.deny(principal.tokenJti(), principal.tokenExpiresAt());
        auditService.record(AuditAction.UPDATE, USER_ENTITY, user.getId(), null, values("passwordChanged", true));
        return issueSession(user);
    }

    @Override
    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        Instant now = Instant.now(clock);
        PasswordResetToken token = passwordResetTokenRepository
                .findByTokenHash(SecureTokens.sha256Hex(request.token()))
                .filter(t -> t.getUsedAt() == null && t.getExpiresAt().isAfter(now))
                .filter(t -> t.getUserAccount().isActive())
                .orElseThrow(() -> new BusinessRuleException(INVALID_RESET_TOKEN,
                        "El enlace de restablecimiento no es válido o expiró. Solicita uno nuevo al administrador."));

        UserAccount user = token.getUserAccount();
        token.setUsedAt(now);
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        refreshTokenService.revokeAll(user);
        auditService.recordAs(user.getId(), AuditAction.UPDATE, USER_ENTITY, user.getId(), null,
                values("passwordReset", true));
    }

    // ------------------------------------------------------------------ utilidades

    private AuthResponse issueSession(UserAccount user) {
        IssuedToken accessToken = jwtService.issueAccessToken(user);
        String refreshToken = refreshTokenService.issue(user);
        return AuthResponse.bearer(accessToken.value(), refreshToken, accessToken.expiresInSeconds(),
                toCurrentUser(user));
    }

    private CurrentUserResponse toCurrentUser(UserAccount user) {
        RoleCode role = user.getRole().getCode();
        Client client = role == RoleCode.CLIENTE ? clientRepository.findByUserAccount(user).orElse(null) : null;
        Boolean profileComplete = role == RoleCode.CLIENTE ? isProfileComplete(client) : null;
        return new CurrentUserResponse(user.getId(), user.getFullName(), user.getEmail(), role,
                permissionCacheService.permissionsOf(role), client != null ? client.getId() : null, profileComplete);
    }

    /** Perfil completo = licencia de conducir registrada y vigente (PRD-02 HU-02-06). */
    private boolean isProfileComplete(Client client) {
        return client != null && client.hasValidLicenseUntil(LocalDate.now(clock));
    }

    private static ConflictException emailAlreadyExists() {
        return new ConflictException(EMAIL_ALREADY_EXISTS, "Ya existe una cuenta con ese correo electrónico.");
    }

    static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
