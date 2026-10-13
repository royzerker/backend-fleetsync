package com.fleetsync.security;

import java.util.Arrays;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.HandlerExceptionResolver;

import com.fleetsync.config.FleetsyncProperties;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Configuración central de Spring Security (CLAUDE.md §6): API stateless con JWT,
 * autorización por permisos con {@code @PreAuthorize} y lista pública cerrada.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    /**
     * Rutas públicas. Swagger solo responde en el perfil dev; /uploads solo sirve archivos (GET);
     * el handshake /ws es público porque la autenticación ocurre en el frame STOMP CONNECT (§8.2).
     */
    public static final String[] PUBLIC_ENDPOINTS = {
            "/actuator/health",
            "/ws",
            "/v3/api-docs/**",
            "/swagger-ui/**",
            "/swagger-ui.html",
            "/uploads/**"
    };

    /** Endpoints públicos de autenticación (solo POST). Tienen su propio rate limit por IP. */
    public static final String[] PUBLIC_AUTH_ENDPOINTS = {
            "/api/v1/auth/login",
            "/api/v1/auth/register",
            "/api/v1/auth/refresh",
            "/api/v1/auth/reset-password"
    };

    /** Ingesta de telemetría (solo POST): sin JWT, autenticada por {@link DeviceApiKeyFilter} (PRD-04). */
    public static final String[] DEVICE_ENDPOINTS = {
            "/api/v1/tracking/telemetry",
            "/api/v1/tracking/telemetry/batch"
    };

    static boolean isDeviceEndpoint(HttpServletRequest request) {
        return HttpMethod.POST.matches(request.getMethod())
                && Arrays.asList(DEVICE_ENDPOINTS).contains(request.getRequestURI());
    }

    static boolean isPublicAuthEndpoint(HttpServletRequest request) {
        if (!HttpMethod.POST.matches(request.getMethod())) {
            return false;
        }
        String path = request.getRequestURI();
        for (String endpoint : PUBLIC_AUTH_ENDPOINTS) {
            if (endpoint.equals(path)) {
                return true;
            }
        }
        return false;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
            ProblemDetailSecurityHandler problemDetailSecurityHandler,
            AccessTokenAuthenticator accessTokenAuthenticator,
            RateLimitService rateLimitService,
            CurrentUserProvider currentUserProvider,
            FleetsyncProperties properties,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver handlerExceptionResolver)
            throws Exception {

        JwtAuthenticationFilter jwtFilter = new JwtAuthenticationFilter(accessTokenAuthenticator, handlerExceptionResolver);
        DeviceApiKeyFilter deviceFilter = new DeviceApiKeyFilter(properties, handlerExceptionResolver);
        RateLimitFilter rateLimitFilter = new RateLimitFilter(rateLimitService, currentUserProvider, properties,
                handlerExceptionResolver);

        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(problemDetailSecurityHandler)
                        .accessDeniedHandler(problemDetailSecurityHandler))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_ENDPOINTS).permitAll()
                        .requestMatchers(HttpMethod.POST, PUBLIC_AUTH_ENDPOINTS).permitAll()
                        .requestMatchers(HttpMethod.POST, DEVICE_ENDPOINTS).permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(deviceFilter, JwtAuthenticationFilter.class)
                .addFilterAfter(rateLimitFilter, JwtAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public ProblemDetailSecurityHandler problemDetailSecurityHandler(
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver handlerExceptionResolver) {
        return new ProblemDetailSecurityHandler(handlerExceptionResolver);
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(FleetsyncProperties properties) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(properties.cors().allowedOrigins());
        config.addAllowedMethod("*");
        config.addAllowedHeader("*");
        config.addExposedHeader("Retry-After");
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
