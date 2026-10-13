package com.fleetsync.dto.response;

/** Sesión emitida en login, registro, refresh y cambio de contraseña. */
public record AuthResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn,
        CurrentUserResponse user) {

    public static AuthResponse bearer(String accessToken, String refreshToken, long expiresIn,
            CurrentUserResponse user) {
        return new AuthResponse(accessToken, refreshToken, "Bearer", expiresIn, user);
    }

    @Override
    public String toString() {
        return "AuthResponse[user=" + user.id() + "]";
    }
}
