package com.fleetsync.security;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.fleetsync.entity.UserAccount;
import com.fleetsync.entity.enums.RoleCode;

/**
 * Usuario autenticado en el {@code SecurityContext}. Autoridades = códigos de
 * permiso del rol + {@code ROLE_<code>} (RN-01-05). Nunca expone el hash de la
 * contraseña fuera de la autenticación.
 */
public record UserPrincipal(
        UUID id,
        String email,
        String fullName,
        RoleCode role,
        boolean active,
        String passwordHash,
        List<String> permissions,
        String tokenJti,
        Instant tokenExpiresAt) implements UserDetails {

    public static UserPrincipal authenticated(UserAccount user, List<String> permissions, String jti, Instant expiresAt) {
        return new UserPrincipal(user.getId(), user.getEmail(), user.getFullName(), user.getRole().getCode(),
                user.isActive(), null, List.copyOf(permissions), jti, expiresAt);
    }

    public static UserPrincipal forCredentials(UserAccount user, List<String> permissions) {
        return new UserPrincipal(user.getId(), user.getEmail(), user.getFullName(), user.getRole().getCode(),
                user.isActive(), user.getPasswordHash(), List.copyOf(permissions), null, null);
    }

    public boolean hasPermission(String permission) {
        return permissions.contains(permission);
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return Stream.concat(
                permissions.stream().map(SimpleGrantedAuthority::new),
                Stream.of(new SimpleGrantedAuthority("ROLE_" + role.name())))
                .toList();
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isEnabled() {
        return active;
    }

    @Override
    public String toString() {
        return "UserPrincipal[id=" + id + ", role=" + role + "]";
    }
}
