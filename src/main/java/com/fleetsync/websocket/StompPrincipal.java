package com.fleetsync.websocket;

import java.security.Principal;

import com.fleetsync.security.UserPrincipal;

public record StompPrincipal(UserPrincipal user) implements Principal {
    @Override
    public String getName() {
        return user.id().toString();
    }
}
