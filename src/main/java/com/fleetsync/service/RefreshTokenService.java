package com.fleetsync.service;

import com.fleetsync.entity.UserAccount;

public interface RefreshTokenService {
    record Rotation(UserAccount user, String newRefreshToken) {
    }

    String issue(UserAccount user);

    Rotation rotate(String rawToken);

    void revoke(String rawToken, UserAccount owner);

    void revokeAll(UserAccount user);
}
