package com.fleetsync.websocket;

import java.time.Clock;
import java.time.Instant;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import com.fleetsync.security.AccessTokenAuthenticator;
import com.fleetsync.security.PermissionCacheService;
import com.fleetsync.security.UserPrincipal;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Seguridad del canal STOMP (CLAUDE.md §8.2):
 * <ul>
 * <li>{@code CONNECT} exige {@code Authorization: Bearer <jwt>} válido; si no, se rechaza la conexión.</li>
 * <li>{@code SUBSCRIBE} solo a destinos conocidos y con el permiso vigente del rol.</li>
 * <li>{@code SEND} siempre se rechaza: el canal es solo servidor → cliente.</li>
 * </ul>
 * Una excepción aquí hace que Spring responda con un frame {@code ERROR}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";

    private final AccessTokenAuthenticator authenticator;
    private final PermissionCacheService permissionCacheService;
    private final Clock clock;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }
        StompCommand command = accessor.getCommand();
        if (command == StompCommand.CONNECT) {
            accessor.setUser(new StompPrincipal(authenticate(accessor)));
        } else if (command == StompCommand.SUBSCRIBE) {
            authorizeSubscription(accessor);
        } else if (command == StompCommand.SEND) {
            throw new AccessDeniedException("El canal en tiempo real es de solo lectura.");
        }
        return message;
    }

    private UserPrincipal authenticate(StompHeaderAccessor accessor) {
        String header = accessor.getFirstNativeHeader("Authorization");
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            throw new AccessDeniedException("Falta el token de acceso.");
        }
        return authenticator.authenticate(header.substring(BEARER_PREFIX.length()).trim(), false)
                .orElseThrow(() -> new AccessDeniedException("Token de acceso inválido o expirado."));
    }

    private void authorizeSubscription(StompHeaderAccessor accessor) {
        if (!(accessor.getUser() instanceof StompPrincipal principal)) {
            throw new AccessDeniedException("Sesión no autenticada.");
        }
        UserPrincipal user = principal.user();
        if (user.tokenExpiresAt() != null && user.tokenExpiresAt().isBefore(Instant.now(clock))) {
            throw new AccessDeniedException("El token de acceso expiró; vuelve a conectar.");
        }
        String destination = accessor.getDestination();
        String permission = RealtimeDestinations.requiredPermission(destination)
                .orElseThrow(() -> new AccessDeniedException("Destino no permitido: " + destination));
        // Permisos vigentes del rol (no los del momento del CONNECT): un cambio de permisos aplica de inmediato.
        if (!permission.isEmpty() && !permissionCacheService.permissionsOf(user.role()).contains(permission)) {
            log.debug("Suscripción rechazada: usuario {} sin {} para {}", user.id(), permission, destination);
            throw new AccessDeniedException("No tienes permiso para suscribirte a " + destination);
        }
    }
}
