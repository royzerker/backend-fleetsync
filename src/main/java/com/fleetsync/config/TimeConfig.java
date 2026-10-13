package com.fleetsync.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TimeConfig {
    @Bean
    public Clock clock(FleetsyncProperties properties) {
        return Clock.system(properties.timezone());
    }
}
