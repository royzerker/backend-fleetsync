package com.fleetsync.security;

import java.time.Clock;
import java.util.List;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

import com.fleetsync.config.RedisConfig;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Rate limiting de ventana fija de 1 minuto con contadores en Redis
 * ({@code fleetsync:ratelimit:<tipo>:<id>:<minuto>}). INCR + EXPIRE en un script
 * Lua para que sea atómico. Si Redis falla, permite la petición (fail-open).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RateLimitService {

    private static final long WINDOW_SECONDS = 60;
    private static final String KEY_PREFIX = RedisConfig.KEY_PREFIX + "ratelimit:";

    private static final RedisScript<Long> INCREMENT_SCRIPT = RedisScript.of("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end
            return count""", Long.class);

    private final StringRedisTemplate redisTemplate;
    private final Clock clock;

    /** Tipo de límite; cada uno tiene su propia variable de entorno (CLAUDE.md §6.7). */
    public enum LimitType {
        API, AUTH, TRACKING
    }

    public record Decision(boolean allowed, long retryAfterSeconds) {
    }

    public Decision consume(LimitType type, String identifier, int limitPerMinute) {
        long epochSecond = clock.instant().getEpochSecond();
        long window = epochSecond / WINDOW_SECONDS;
        long retryAfter = WINDOW_SECONDS - (epochSecond % WINDOW_SECONDS);
        String key = KEY_PREFIX + type.name().toLowerCase() + ":" + identifier + ":" + window;
        try {
            Long count = redisTemplate.execute(INCREMENT_SCRIPT, List.of(key), String.valueOf(WINDOW_SECONDS + 1));
            boolean allowed = count == null || count <= limitPerMinute;
            return new Decision(allowed, allowed ? 0 : retryAfter);
        } catch (RuntimeException ex) {
            log.warn("Redis no disponible: rate limiting omitido", ex);
            return new Decision(true, 0);
        }
    }
}
