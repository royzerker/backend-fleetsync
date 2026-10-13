package com.fleetsync.service;

import com.fleetsync.entity.UserAccount;

/** Refresh tokens opacos con rotación y detección de reutilización (PRD-01 RN-01-04). */
public interface RefreshTokenService {

    record Rotation(UserAccount user, String newRefreshToken) {
    }

    /** Emite un refresh token nuevo y devuelve su valor en claro (solo se guarda el hash). */
    String issue(UserAccount user);

    /**
     * Revoca el token presentado y emite uno nuevo. Si el token ya estaba revocado
     * (reutilización), revoca todos los del usuario.
     *
     * @throws com.fleetsync.exception.UnauthorizedException si el token no es válido
     */
    Rotation rotate(String rawToken);

    /** Revoca el token si pertenece al usuario; ignora tokens ajenos o inexistentes. */
    void revoke(String rawToken, UserAccount owner);

    void revokeAll(UserAccount user);
}
