package com.fleetsync.dto.response;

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
