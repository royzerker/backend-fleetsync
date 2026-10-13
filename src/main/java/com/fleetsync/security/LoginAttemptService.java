package com.fleetsync.security;

import java.time.Duration;
import java.util.Locale;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.config.RedisConfig;
import com.fleetsync.exception.AccountLockedException;

import lombok.extern.slf4j.Slf4j;

/**
 * Bloqueo temporal por cuenta tras intentos fallidos (RN-01-08). Clave
 * {@code fleetsync:login:fail:<email>}; cada fallo renueva el TTL. Se aplica
 * también a correos inexistentes para no revelar qué cuentas existen.
 * Si Redis falla, no bloquea (fail-open) y sigue aplicando el rate limit por IP.
 */
@Slf4j
@Service
public class LoginAttemptService {

    private static final String KEY_PREFIX = RedisConfig.KEY_PREFIX + "login:fail:";

    private final StringRedisTemplate redisTemplate;
    private final int maxAttempts;
    private final Duration lockDuration;

    public LoginAttemptService(StringRedisTemplate redisTemplate, FleetsyncProperties properties) {
        this.redisTemplate = redisTemplate;
        this.maxAttempts = properties.login().maxFailedAttempts();
        this.lockDuration = properties.login().lockDuration();
    }

    /** @throws AccountLockedException si la cuenta superó el máximo de intentos */
    public void checkNotLocked(String email) {
        String key = key(email);
        try {
            String value = redisTemplate.opsForValue().get(key);
            if (value != null && Integer.parseInt(value) >= maxAttempts) {
                Long ttl = redisTemplate.getExpire(key);
                throw new AccountLockedException(ttl == null || ttl < 0 ? lockDuration.toSeconds() : ttl);
            }
        } catch (AccountLockedException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("Redis no disponible: no se verifica el bloqueo por intentos de login", ex);
        }
    }

    public void recordFailure(String email) {
        String key = key(email);
        try {
            redisTemplate.opsForValue().increment(key);
            redisTemplate.expire(key, lockDuration);
        } catch (RuntimeException ex) {
            log.warn("Redis no disponible: no se registra el intento fallido de login", ex);
        }
    }

    public void reset(String email) {
        try {
            redisTemplate.delete(key(email));
        } catch (RuntimeException ex) {
            log.warn("Redis no disponible: no se reinicia el contador de intentos de login", ex);
        }
    }

    private static String key(String email) {
        return KEY_PREFIX + email.trim().toLowerCase(Locale.ROOT);
    }
}
