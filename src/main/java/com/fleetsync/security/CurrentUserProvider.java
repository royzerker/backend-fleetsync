package com.fleetsync.security;

import java.util.Optional;
import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import com.fleetsync.exception.UnauthorizedException;

@Component
public class CurrentUserProvider {
    public Optional<UserPrincipal> find() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof UserPrincipal principal) {
            return Optional.of(principal);
        }
        return Optional.empty();
    }

    public UserPrincipal get() {
        return find().orElseThrow(() -> new UnauthorizedException("UNAUTHORIZED",
                "Debes iniciar sesión para acceder a este recurso."));
    }

    public UUID currentUserId() {
        return get().id();
    }
}
