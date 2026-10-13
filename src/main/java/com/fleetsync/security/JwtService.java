package com.fleetsync.security;

import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import javax.crypto.SecretKey;

import org.springframework.stereotype.Service;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.entity.UserAccount;
import com.fleetsync.entity.enums.RoleCode;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

/**
 * Emisión y validación de access tokens JWT (RN-01-03): HS256 con un secreto
 * Base64 de al menos 256 bits tomado de {@code JWT_SECRET}. Claims: {@code sub}
 * (UUID del usuario), {@code jti}, {@code role}, {@code iat}, {@code exp}.
 * Los permisos no viajan en el token (CLAUDE.md §6.1).
 */
@Service
public class JwtService {

    private static final String ROLE_CLAIM = "role";
    private static final int MIN_SECRET_BYTES = 32;

    private final SecretKey key;
    private final Clock clock;
    private final long accessTokenSeconds;

    public JwtService(FleetsyncProperties properties, Clock clock) {
        this.key = buildKey(properties.jwt().secret());
        this.clock = clock;
        this.accessTokenSeconds = properties.jwt().accessTokenExpiration().toSeconds();
    }

    public record IssuedToken(String value, String jti, Instant expiresAt, long expiresInSeconds) {
    }

    public record JwtClaims(UUID userId, String jti, RoleCode role, Instant expiresAt) {
    }

    public IssuedToken issueAccessToken(UserAccount user) {
        Instant now = Instant.now(clock);
        Instant expiresAt = now.plusSeconds(accessTokenSeconds);
        String jti = UUID.randomUUID().toString();
        String token = Jwts.builder()
                .subject(user.getId().toString())
                .id(jti)
                .claim(ROLE_CLAIM, user.getRole().getCode().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        return new IssuedToken(token, jti, expiresAt, accessTokenSeconds);
    }

    /**
     * Valida firma, algoritmo y expiración.
     *
     * @throws JwtException si el token es inválido, está expirado o le faltan claims
     */
    public JwtClaims parse(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .clock(() -> Date.from(Instant.now(clock)))
                .build()
                .parseSignedClaims(token)
                .getPayload();

        if (claims.getSubject() == null || claims.getId() == null || claims.get(ROLE_CLAIM) == null
                || claims.getExpiration() == null) {
            throw new JwtException("Faltan claims obligatorios");
        }
        try {
            return new JwtClaims(
                    UUID.fromString(claims.getSubject()),
                    claims.getId(),
                    RoleCode.valueOf(claims.get(ROLE_CLAIM, String.class)),
                    claims.getExpiration().toInstant());
        } catch (IllegalArgumentException ex) {
            throw new JwtException("Claims con formato inválido", ex);
        }
    }

    private static SecretKey buildKey(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("JWT_SECRET no está configurado");
        }
        byte[] bytes;
        try {
            bytes = Decoders.BASE64.decode(secret);
        } catch (RuntimeException ex) {
            throw new IllegalStateException("JWT_SECRET debe estar codificado en Base64", ex);
        }
        if (bytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("JWT_SECRET debe tener al menos 256 bits");
        }
        return Keys.hmacShaKeyFor(bytes);
    }
}
