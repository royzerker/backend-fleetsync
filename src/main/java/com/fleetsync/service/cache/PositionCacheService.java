package com.fleetsync.service.cache;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.stereotype.Component;

import com.fleetsync.config.RedisConfig;
import com.fleetsync.event.VehiclePositionUpdatedEvent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class PositionCacheService {
    private static final String POSITION_PREFIX = RedisConfig.KEY_PREFIX + "fleet:position:";
    private static final String THROTTLE_PREFIX = RedisConfig.KEY_PREFIX + "fleet:throttle:";
    private static final Duration POSITION_TTL = Duration.ofHours(24);
    private static final Duration THROTTLE_WINDOW = Duration.ofSeconds(1);

    private final StringRedisTemplate redisTemplate;

    public record CachedPosition(BigDecimal latitude, BigDecimal longitude, BigDecimal speedKmh, Short headingDeg,
            Instant recordedAt) {
    }

    public void save(VehiclePositionUpdatedEvent event) {
        Map<String, String> hash = new HashMap<>();
        hash.put("lat", event.latitude().toPlainString());
        hash.put("lng", event.longitude().toPlainString());
        hash.put("recordedAt", event.recordedAt().toString());
        hash.put("plate", event.plate());
        hash.put("status", event.status().name());
        if (event.speedKmh() != null) {
            hash.put("speedKmh", event.speedKmh().toPlainString());
        }
        if (event.headingDeg() != null) {
            hash.put("headingDeg", event.headingDeg().toString());
        }
        try {
            String key = POSITION_PREFIX + event.vehicleId();
            redisTemplate.opsForHash().putAll(key, hash);
            redisTemplate.expire(key, POSITION_TTL);
        } catch (RuntimeException ex) {
            log.warn("No se pudo guardar la posición en Redis", ex);
        }
    }

    public Map<UUID, CachedPosition> findAll(Collection<UUID> vehicleIds) {
        if (vehicleIds.isEmpty()) {
            return Map.of();
        }
        List<UUID> ids = List.copyOf(vehicleIds);
        RedisSerializer<String> serializer = redisTemplate.getStringSerializer();
        try {
            List<Object> results = redisTemplate.executePipelined((RedisCallback<Object>) connection -> {
                ids.forEach(id -> connection.hashCommands().hGetAll(serializer.serialize(POSITION_PREFIX + id)));
                return null;
            });
            Map<UUID, CachedPosition> positions = new HashMap<>();
            for (int i = 0; i < ids.size(); i++) {
                UUID id = ids.get(i);
                toPosition(results.get(i)).ifPresent(position -> positions.put(id, position));
            }
            return positions;
        } catch (RuntimeException ex) {
            log.warn("Redis no disponible: snapshot de posiciones desde la BD", ex);
            return Map.of();
        }
    }

    public boolean tryAcquireBroadcast(UUID vehicleId) {
        try {
            return Boolean.TRUE.equals(redisTemplate.opsForValue()
                    .setIfAbsent(THROTTLE_PREFIX + vehicleId, "1", THROTTLE_WINDOW));
        } catch (RuntimeException ex) {
            log.warn("Redis no disponible: se omite la difusión de la posición", ex);
            return false;
        }
    }

    private static Optional<CachedPosition> toPosition(Object raw) {
        if (!(raw instanceof Map<?, ?> map) || map.isEmpty() || map.get("lat") == null) {
            return Optional.empty();
        }
        return Optional.of(new CachedPosition(
                new BigDecimal(map.get("lat").toString()),
                new BigDecimal(map.get("lng").toString()),
                map.get("speedKmh") != null ? new BigDecimal(map.get("speedKmh").toString()) : null,
                map.get("headingDeg") != null ? Short.valueOf(map.get("headingDeg").toString()) : null,
                Instant.parse(map.get("recordedAt").toString())));
    }
}
