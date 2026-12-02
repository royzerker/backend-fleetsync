package com.fleetsync.config;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

@Configuration
public class OpenApiConfig {
    private static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI fleetsyncOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("FleetSync API")
                        .description("API REST del sistema de gestión de alquiler de flotas vehiculares")
                        .version("v1"))
                .components(new Components().addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
    }

    // Credenciales de ejemplo del login en Swagger; la contraseña solo llega por entorno, nunca desde el repositorio.
    @Bean
    public OpenApiCustomizer loginExampleCustomizer(
            @Value("${fleetsync.docs.login-email:admin@fleetsync.com}") String email,
            @Value("${fleetsync.docs.login-password:}") String password) {
        return openApi -> {
            if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
                return;
            }
            var schemas = openApi.getComponents().getSchemas();
            var login = schemas.get("LoginRequest");
            if (login != null) {
                Map<String, String> example = new LinkedHashMap<>();
                example.put("email", email);
                example.put("password", password.isBlank() ? "string" : password);
                login.setExample(example);
            }
            // Sin esto Swagger manda sort=["string"] por defecto en cada listado.
            var pageable = schemas.get("Pageable");
            if (pageable != null) {
                pageable.setExample(Map.of("page", 0, "size", 10));
            }
        };
    }
}
