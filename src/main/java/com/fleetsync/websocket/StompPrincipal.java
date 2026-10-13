package com.fleetsync.websocket;

import java.security.Principal;

import com.fleetsync.security.UserPrincipal;

/**
 * Usuario de una sesión STOMP. Su nombre es el id del usuario: así
 * {@code convertAndSendToUser(userId, ...)} entrega en {@code /user/queue/...}
 * solo a las sesiones de ese usuario, aunque cambie su correo.
 */
public record StompPrincipal(UserPrincipal user) implements Principal {

    @Override
    public String getName() {
        return user.id().toString();
    }
}
