package com.fleetsync.service.cache;

import java.time.Duration;
import java.util.function.Supplier;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import com.fleetsync.config.RedisConfig;
import com.fleetsync.dto.response.DashboardResponses.DashboardKpis;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

/**
 * Caché de los KPIs del dashboard (PRD-10 §10): {@code fleetsync:kpi:dashboard}, 5 min.
 * Se invalida con cada {@code DashboardKpisChangedEvent} o cambio de estado de un
 * vehículo (HU-10-02). Si Redis falla, se calcula desde la BD (fail-open, CLAUDE.md §9.2).
 */
@Slf4j
@Component
public class DashboardKpiCache {

    static final String KEY = RedisConfig.KEY_PREFIX + "kpi:dashboard";
    private static final Duration TTL = Duration.ofMinutes(5);

    private final StringRedisTemplate redisTemplate;
    private final JsonMapper jsonMapper;

    public DashboardKpiCache(StringRedisTemplate redisTemplate, JsonMapper jsonMapper) {
        this.redisTemplate = redisTemplate;
        this.jsonMapper = jsonMapper;
    }

    public DashboardKpis getOrLoad(Supplier<DashboardKpis> loader) {
        try {
            String cached = redisTemplate.opsForValue().get(KEY);
            if (cached != null) {
                return jsonMapper.readValue(cached, DashboardKpis.class);
            }
        } catch (RuntimeException ex) {
            log.warn("No se pudieron leer los KPIs desde Redis", ex);
        }
        DashboardKpis kpis = loader.get();
        try {
            redisTemplate.opsForValue().set(KEY, jsonMapper.writeValueAsString(kpis), TTL);
        } catch (RuntimeException ex) {
            log.warn("No se pudieron guardar los KPIs en Redis", ex);
        }
        return kpis;
    }

    public void invalidate() {
        try {
            redisTemplate.delete(KEY);
        } catch (RuntimeException ex) {
            log.warn("No se pudo invalidar la caché de KPIs", ex);
        }
    }
}
