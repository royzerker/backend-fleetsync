package com.fleetsync.security;

import java.io.IOException;

import org.springframework.http.HttpMethod;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.exception.RateLimitExceededException;
import com.fleetsync.security.RateLimitService.Decision;
import com.fleetsync.security.RateLimitService.LimitType;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/**
 * Rate limiting centralizado para {@code /api/**} (CLAUDE.md §6.6–6.7):
 * <ul>
 * <li>AUTH: endpoints públicos de autenticación, por IP ({@code AUTH_RATE_LIMIT_PER_MINUTE}).</li>
 * <li>API: el resto, por usuario autenticado o por IP si es anónimo ({@code API_RATE_LIMIT_PER_MINUTE}).</li>
 * </ul>
 * Se ejecuta después de {@link JwtAuthenticationFilter} para conocer al usuario.
 * Lo crea {@link SecurityConfig} (no es un {@code @Component}).
 */
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimitService rateLimitService;
    private final CurrentUserProvider currentUserProvider;
    private final FleetsyncProperties properties;
    private final HandlerExceptionResolver handlerExceptionResolver;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // La telemetría se limita por dispositivo en TelemetryService (el body identifica al dispositivo).
        return !request.getRequestURI().startsWith("/api/")
                || HttpMethod.OPTIONS.matches(request.getMethod())
                || SecurityConfig.isDeviceEndpoint(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Decision decision;
        if (SecurityConfig.isPublicAuthEndpoint(request)) {
            decision = rateLimitService.consume(LimitType.AUTH, "ip:" + request.getRemoteAddr(),
                    properties.rateLimit().authPerMinute());
        } else {
            String identifier = currentUserProvider.find()
                    .map(user -> "user:" + user.id())
                    .orElse("ip:" + request.getRemoteAddr());
            decision = rateLimitService.consume(LimitType.API, identifier, properties.rateLimit().apiPerMinute());
        }

        if (!decision.allowed()) {
            handlerExceptionResolver.resolveException(request, response, null,
                    new RateLimitExceededException(decision.retryAfterSeconds()));
            return;
        }
        chain.doFilter(request, response);
    }
}
