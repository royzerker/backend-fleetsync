package com.fleetsync.service.impl;

import java.time.Clock;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.entity.RefreshToken;
import com.fleetsync.entity.UserAccount;
import com.fleetsync.exception.UnauthorizedException;
import com.fleetsync.repository.RefreshTokenRepository;
import com.fleetsync.security.SecureTokens;
import com.fleetsync.service.RefreshTokenService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class RefreshTokenServiceImpl implements RefreshTokenService {

    public static final String INVALID_REFRESH_TOKEN = "INVALID_REFRESH_TOKEN";
    private static final String INVALID_MESSAGE = "La sesión no es válida o expiró. Inicia sesión nuevamente.";

    private final RefreshTokenRepository refreshTokenRepository;
    private final FleetsyncProperties properties;
    private final Clock clock;

    @Override
    @Transactional
    public String issue(UserAccount user) {
        String rawToken = SecureTokens.newToken();
        RefreshToken token = new RefreshToken();
        token.setUserAccount(user);
        token.setTokenHash(SecureTokens.sha256Hex(rawToken));
        token.setExpiresAt(Instant.now(clock).plus(properties.jwt().refreshTokenExpiration()));
        refreshTokenRepository.save(token);
        return rawToken;
    }

    /** {@code noRollbackFor}: la revocación masiva por reutilización debe persistir aunque se lance 401. */
    @Override
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public Rotation rotate(String rawToken) {
        Instant now = Instant.now(clock);
        RefreshToken token = refreshTokenRepository.findByTokenHash(SecureTokens.sha256Hex(rawToken))
                .orElseThrow(RefreshTokenServiceImpl::invalid);
        UserAccount user = token.getUserAccount();

        if (token.getRevokedAt() != null) {
            log.warn("Reutilización de refresh token detectada para el usuario {}; se revocan todas sus sesiones",
                    user.getId());
            refreshTokenRepository.revokeAllActiveByUser(user, now);
            throw invalid();
        }
        if (!token.getExpiresAt().isAfter(now) || !user.isActive()) {
            throw invalid();
        }

        token.setRevokedAt(now);
        return new Rotation(user, issue(user));
    }

    @Override
    @Transactional
    public void revoke(String rawToken, UserAccount owner) {
        refreshTokenRepository.findByTokenHash(SecureTokens.sha256Hex(rawToken))
                .filter(token -> token.getUserAccount().getId().equals(owner.getId()))
                .filter(token -> token.getRevokedAt() == null)
                .ifPresent(token -> token.setRevokedAt(Instant.now(clock)));
    }

    @Override
    @Transactional
    public void revokeAll(UserAccount user) {
        refreshTokenRepository.revokeAllActiveByUser(user, Instant.now(clock));
    }

    private static UnauthorizedException invalid() {
        return new UnauthorizedException(INVALID_REFRESH_TOKEN, INVALID_MESSAGE);
    }
}
