package com.fleetsync.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Reloj del negocio en la zona horaria configurada (America/Lima).
 * Los services obtienen "hoy" con {@code LocalDate.now(clock)} para que
 * las pruebas puedan fijar la fecha.
 */
@Configuration
public class TimeConfig {

    @Bean
    public Clock clock(FleetsyncProperties properties) {
        return Clock.system(properties.timezone());
    }
}
