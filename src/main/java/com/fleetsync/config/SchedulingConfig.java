package com.fleetsync.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Habilita los jobs {@code @Scheduled} (CLAUDE.md §10). El tamaño del pool se
 * configura con {@code spring.task.scheduling.pool.size}.
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
