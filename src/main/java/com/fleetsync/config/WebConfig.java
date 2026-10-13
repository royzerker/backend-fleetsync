package com.fleetsync.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.fleetsync.service.impl.LocalStorageService;

import lombok.RequiredArgsConstructor;

/**
 * Publica los archivos subidos en {@code /uploads/**} (solo lectura). Son imágenes
 * del catálogo con nombres UUID no adivinables; por eso la ruta es pública
 * (ver {@code SecurityConfig.PUBLIC_ENDPOINTS}).
 */
@Configuration
@RequiredArgsConstructor
public class WebConfig implements WebMvcConfigurer {

    private final LocalStorageService storageService;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler(LocalStorageService.PUBLIC_PREFIX + "**")
                .addResourceLocations(storageService.root().toUri().toString());
    }
}
