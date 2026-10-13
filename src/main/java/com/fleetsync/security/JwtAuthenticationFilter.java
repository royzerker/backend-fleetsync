package com.fleetsync.security;

import java.io.IOException;
import java.util.Set;

import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import com.fleetsync.exception.ServiceUnavailableException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/**
 * Autentica peticiones con {@code Authorization: Bearer <jwt>} (RN-01-06): firma y
 * expiración válidas, {@code jti} fuera de la denylist, usuario existente y activo.
 * Un token inválido no corta la cadena: la petición sigue sin autenticación y el
 * entry point responde 401 si el endpoint lo requiere.
 * <p>
 * No es un {@code @Component} para que Spring Boot no lo registre también como
 * filtro de servlet; lo crea {@link SecurityConfig}.
 */
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final Set<String> READ_METHODS = Set.of("GET", "HEAD", "OPTIONS");

    private final AccessTokenAuthenticator authenticator;
    private final HandlerExceptionResolver handlerExceptionResolver;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            chain.doFilter(request, response);
            return;
        }

        try {
            authenticate(header.substring(BEARER_PREFIX.length()).trim(), request);
        } catch (ServiceUnavailableException ex) {
            handlerExceptionResolver.resolveException(request, response, null, ex);
            return;
        }
        chain.doFilter(request, response);
    }

    private void authenticate(String token, HttpServletRequest request) {
        boolean writeRequest = !READ_METHODS.contains(request.getMethod());
        authenticator.authenticate(token, writeRequest).ifPresent(principal -> {
            var authentication = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authentication);
        });
    }
}
