package com.fleetsync.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.exception.UnauthorizedException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/**
 * Autentica la ingesta de telemetría con {@code X-Device-Key} (PRD-04 HU-04-01,
 * RN-04-03): comparación en tiempo constante y la key nunca se registra. Sin key
 * configurada se rechaza todo. Lo crea {@link SecurityConfig} (no es bean).
 */
@RequiredArgsConstructor
public class DeviceApiKeyFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Device-Key";
    public static final String INVALID_DEVICE_KEY = "INVALID_DEVICE_KEY";

    private final FleetsyncProperties properties;
    private final HandlerExceptionResolver handlerExceptionResolver;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !SecurityConfig.isDeviceEndpoint(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!matches(request.getHeader(HEADER), properties.tracking().deviceApiKey())) {
            handlerExceptionResolver.resolveException(request, response, null,
                    new UnauthorizedException(INVALID_DEVICE_KEY, "API key de dispositivo inválida o ausente."));
            return;
        }
        chain.doFilter(request, response);
    }

    static boolean matches(String provided, String expected) {
        if (provided == null || expected == null || expected.isBlank()) {
            return false;
        }
        return MessageDigest.isEqual(provided.getBytes(StandardCharsets.UTF_8), expected.getBytes(StandardCharsets.UTF_8));
    }
}
