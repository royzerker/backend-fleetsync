package com.fleetsync.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import com.fleetsync.config.RedisConfig;
import com.fleetsync.exception.ServiceUnavailableException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Denylist de access tokens revocados por logout: {@code fleetsync:jwt:deny:<jti>}
 * con TTL = tiempo restante del token (CLAUDE.md §9.1).
 * <p>
 * Si Redis falla: en lecturas se permite el acceso (fail-open); en escrituras se
 * rechaza con 503 (fail-closed), porque no se puede garantizar que el token no
 * haya sido revocado (CLAUDE.md §9.2).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TokenDenylistService {

    public static final String UNAVAILABLE_CODE = "TOKEN_VALIDATION_UNAVAILABLE";

    private static final String KEY_PREFIX = RedisConfig.KEY_PREFIX + "jwt:deny:";

    private final StringRedisTemplate redisTemplate;
    private final Clock clock;

    public void deny(String jti, Instant expiresAt) {
        Duration ttl = Duration.between(Instant.now(clock), expiresAt);
        if (ttl.isNegative() || ttl.isZero()) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(KEY_PREFIX + jti, "1", ttl);
        } catch (RuntimeException ex) {
            log.warn("No se pudo registrar el token en la denylist de Redis", ex);
        }
    }

    public boolean isDenied(String jti, boolean writeRequest) {
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(KEY_PREFIX + jti));
        } catch (RuntimeException ex) {
            if (writeRequest) {
                log.error("Redis no disponible: se rechaza una operación de escritura (denylist JWT)", ex);
                throw new ServiceUnavailableException(UNAVAILABLE_CODE,
                        "El servicio no está disponible temporalmente. Inténtalo en unos minutos.");
            }
            log.warn("Redis no disponible: se omite la verificación de denylist en una lectura", ex);
            return false;
        }
    }
}
