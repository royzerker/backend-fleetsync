package com.fleetsync.service.cache;

import java.time.Duration;
import java.util.Optional;
import java.util.function.Supplier;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.fleetsync.config.RedisConfig;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.dto.response.VehicleResponses.RentalCatalogItemResponse;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Caché del catálogo de alquiler (PRD-03 §10): 60 s por combinación de filtros.
 * Las claves incluyen un número de versión ({@code fleetsync:rental-catalog:version});
 * invalidar = incrementar la versión, sin recorrer claves. Si Redis falla, se
 * consulta la BD (fail-open, CLAUDE.md §9.2).
 */
@Slf4j
@Component
public class RentalCatalogCache {

    private static final String PREFIX = RedisConfig.KEY_PREFIX + "rental-catalog:";
    private static final String VERSION_KEY = PREFIX + "version";
    private static final Duration TTL = Duration.ofSeconds(60);
    private static final TypeReference<PageResponse<RentalCatalogItemResponse>> PAGE_TYPE = new TypeReference<>() {
    };

    private final StringRedisTemplate redisTemplate;
    private final JsonMapper jsonMapper;

    public RentalCatalogCache(StringRedisTemplate redisTemplate, JsonMapper jsonMapper) {
        this.redisTemplate = redisTemplate;
        this.jsonMapper = jsonMapper;
    }

    public PageResponse<RentalCatalogItemResponse> getOrLoad(String queryKey,
            Supplier<PageResponse<RentalCatalogItemResponse>> loader) {
        Optional<String> key = currentKey(queryKey);
        if (key.isPresent()) {
            try {
                String cached = redisTemplate.opsForValue().get(key.get());
                if (cached != null) {
                    return jsonMapper.readValue(cached, PAGE_TYPE);
                }
            } catch (RuntimeException ex) {
                log.warn("No se pudo leer el catálogo desde Redis", ex);
            }
        }
        PageResponse<RentalCatalogItemResponse> page = loader.get();
        key.ifPresent(k -> {
            try {
                redisTemplate.opsForValue().set(k, jsonMapper.writeValueAsString(page), TTL);
            } catch (RuntimeException ex) {
                log.warn("No se pudo guardar el catálogo en Redis", ex);
            }
        });
        return page;
    }

    /** Invalida todo el catálogo después del commit (o de inmediato si no hay transacción). */
    public void invalidateAfterCommit() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    invalidate();
                }
            });
        } else {
            invalidate();
        }
    }

    private void invalidate() {
        try {
            redisTemplate.opsForValue().increment(VERSION_KEY);
        } catch (RuntimeException ex) {
            log.warn("No se pudo invalidar el catálogo en Redis; expirará por TTL", ex);
        }
    }

    private Optional<String> currentKey(String queryKey) {
        try {
            String version = redisTemplate.opsForValue().get(VERSION_KEY);
            return Optional.of(PREFIX + (version == null ? "0" : version) + ":" + queryKey);
        } catch (RuntimeException ex) {
            log.warn("Redis no disponible: catálogo sin caché", ex);
            return Optional.empty();
        }
    }
}
