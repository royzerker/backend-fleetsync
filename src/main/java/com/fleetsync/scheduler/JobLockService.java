package com.fleetsync.scheduler;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import com.fleetsync.config.RedisConfig;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Lock distribuido en Redis para que un job no se ejecute en paralelo en varias
 * instancias (CLAUDE.md §10). Clave: {@code fleetsync:lock:job:<nombre>}.
 * <p>
 * Si Redis no está disponible el job se ejecuta igual (fail-open): los jobs son
 * idempotentes, así que una ejecución duplicada no corrompe datos.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JobLockService {

    private static final String KEY_PREFIX = RedisConfig.KEY_PREFIX + "lock:job:";

    /** Libera el lock solo si sigue siendo nuestro (no borra el lock de otra instancia). */
    private static final RedisScript<Long> RELEASE_SCRIPT = RedisScript.of(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private final StringRedisTemplate redisTemplate;

    /**
     * Ejecuta {@code task} si se obtiene el lock {@code jobName} durante como máximo {@code maxDuration}.
     *
     * @return {@code true} si la tarea se ejecutó; {@code false} si otra instancia tenía el lock
     */
    public boolean runWithLock(String jobName, Duration maxDuration, Runnable task) {
        String key = KEY_PREFIX + jobName;
        String token = UUID.randomUUID().toString();

        Boolean acquired;
        try {
            acquired = redisTemplate.opsForValue().setIfAbsent(key, token, maxDuration);
        } catch (RuntimeException ex) {
            log.warn("Redis no disponible para el lock del job {}; se ejecuta sin lock", jobName, ex);
            task.run();
            return true;
        }

        if (!Boolean.TRUE.equals(acquired)) {
            log.info("Job {} omitido: otra instancia tiene el lock", jobName);
            return false;
        }

        try {
            task.run();
            return true;
        } finally {
            release(key, token, jobName);
        }
    }

    private void release(String key, String token, String jobName) {
        try {
            redisTemplate.execute(RELEASE_SCRIPT, List.of(key), token);
        } catch (RuntimeException ex) {
            log.warn("No se pudo liberar el lock del job {}; expirará por TTL", jobName, ex);
        }
    }
}
