package com.fleetsync.security;

import java.util.Optional;

import org.springframework.stereotype.Component;

import com.fleetsync.repository.UserAccountRepository;
import com.fleetsync.security.JwtService.JwtClaims;

import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class AccessTokenAuthenticator {
    private final JwtService jwtService;
    private final TokenDenylistService denylistService;
    private final UserAccountRepository userRepository;
    private final PermissionCacheService permissionCacheService;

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
