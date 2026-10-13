package com.fleetsync.security;

import java.util.Optional;

import org.springframework.stereotype.Component;

import com.fleetsync.repository.UserAccountRepository;
import com.fleetsync.security.JwtService.JwtClaims;

import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Valida un access token (RN-01-06): firma y expiración, {@code jti} fuera de la
 * denylist y usuario existente y activo. Lo usan el filtro HTTP y el frame STOMP
 * {@code CONNECT} (CLAUDE.md §8.2) para aplicar exactamente las mismas reglas.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AccessTokenAuthenticator {

    private final JwtService jwtService;
    private final TokenDenylistService denylistService;
    private final UserAccountRepository userRepository;
    private final PermissionCacheService permissionCacheService;

    /**
     * @param writeRequest si Redis no responde, la denylist falla cerrada en escrituras
     * @throws com.fleetsync.exception.ServiceUnavailableException si no se puede verificar la denylist en una escritura
     */
    public Optional<UserPrincipal> authenticate(String token, boolean writeRequest) {
        JwtClaims claims;
        try {
            claims = jwtService.parse(token);
        } catch (JwtException | IllegalArgumentException ex) {
            log.debug("JWT rechazado: {}", ex.getMessage());
            return Optional.empty();
        }
        if (denylistService.isDenied(claims.jti(), writeRequest)) {
            return Optional.empty();
        }
        return userRepository.findWithRoleById(claims.userId())
                .filter(user -> user.isActive())
                .map(user -> UserPrincipal.authenticated(user,
                        permissionCacheService.permissionsOf(user.getRole().getCode()),
                        claims.jti(), claims.expiresAt()));
    }
}
