package com.fleetsync.config;

import java.time.Duration;

import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.LoggingCacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import org.springframework.data.redis.serializer.RedisSerializer;

/**
 * Configuración de Redis (CLAUDE.md §9): valores en JSON, claves con prefijo
 * {@code fleetsync:} y TTL explícito en cada caché.
 */
@Configuration
@EnableCaching
public class RedisConfig implements CachingConfigurer {

    public static final String KEY_PREFIX = "fleetsync:";

    /** Nombres de caché con su TTL. Agregar aquí cada caché nueva. */
    public static final class CacheNames {
        public static final String ROLE_PERMISSIONS = "perm-role";
        public static final String KPIS = "kpi";

        private CacheNames() {
        }
    }

    /** Si Redis falla, la caché se ignora y se consulta la BD (fail-open, CLAUDE.md §9.2). */
    @Override
    public CacheErrorHandler errorHandler() {
        return new LoggingCacheErrorHandler();
    }

    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);
        template.setKeySerializer(RedisSerializer.string());
        template.setHashKeySerializer(RedisSerializer.string());
        template.setValueSerializer(RedisSerializer.json());
        template.setHashValueSerializer(RedisSerializer.json());
        return template;
    }

    @Bean
    public RedisCacheConfiguration redisCacheConfiguration() {
        return RedisCacheConfiguration.defaultCacheConfig()
                .prefixCacheNameWith(KEY_PREFIX)
                .entryTtl(Duration.ofMinutes(10))
                .disableCachingNullValues()
                .serializeValuesWith(SerializationPair.fromSerializer(RedisSerializer.json()));
    }

    @Bean
    public RedisCacheManagerBuilderCustomizer cacheTtlCustomizer(RedisCacheConfiguration defaults) {
        return builder -> builder
                .withCacheConfiguration(CacheNames.ROLE_PERMISSIONS, defaults.entryTtl(Duration.ofMinutes(10)))
                .withCacheConfiguration(CacheNames.KPIS, defaults.entryTtl(Duration.ofMinutes(5)));
    }
}
