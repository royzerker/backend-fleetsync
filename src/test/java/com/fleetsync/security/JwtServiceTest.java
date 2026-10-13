package com.fleetsync.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.entity.Role;
import com.fleetsync.entity.UserAccount;
import com.fleetsync.entity.enums.RoleCode;
import com.fleetsync.security.JwtService.IssuedToken;
import com.fleetsync.security.JwtService.JwtClaims;

import io.jsonwebtoken.JwtException;

class JwtServiceTest {

    private static final String SECRET = Base64.getEncoder()
            .encodeToString("0123456789abcdef0123456789abcdef-test".getBytes());
    private static final Instant NOW = Instant.parse("2026-10-08T15:00:00Z");

    @Test
    void issueAndParse_validToken_returnsClaims() {
        JwtService service = service(SECRET, Clock.fixed(NOW, ZoneOffset.UTC));
        UserAccount user = user(RoleCode.OPERADOR);

        IssuedToken token = service.issueAccessToken(user);
        JwtClaims claims = service.parse(token.value());

        assertThat(claims.userId()).isEqualTo(user.getId());
        assertThat(claims.role()).isEqualTo(RoleCode.OPERADOR);
        assertThat(claims.jti()).isEqualTo(token.jti());
        assertThat(claims.expiresAt()).isEqualTo(NOW.plus(Duration.ofMinutes(15)));
        assertThat(token.expiresInSeconds()).isEqualTo(900);
    }

    @Test
    void parse_expiredToken_isRejected() {
        String token = service(SECRET, Clock.fixed(NOW, ZoneOffset.UTC)).issueAccessToken(user(RoleCode.CLIENTE)).value();
        JwtService later = service(SECRET, Clock.fixed(NOW.plus(Duration.ofMinutes(16)), ZoneOffset.UTC));

        assertThatThrownBy(() -> later.parse(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void parse_tokenSignedWithOtherKey_isRejected() {
        String otherSecret = Base64.getEncoder().encodeToString("another-secret-another-secret-12345".getBytes());
        String token = service(otherSecret, Clock.fixed(NOW, ZoneOffset.UTC)).issueAccessToken(user(RoleCode.CLIENTE)).value();

        assertThatThrownBy(() -> service(SECRET, Clock.fixed(NOW, ZoneOffset.UTC)).parse(token))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void parse_tamperedToken_isRejected() {
        JwtService service = service(SECRET, Clock.fixed(NOW, ZoneOffset.UTC));
        String token = service.issueAccessToken(user(RoleCode.CLIENTE)).value();
        String[] parts = token.split("\\.");
        String forgedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(("{\"sub\":\"" + UUID.randomUUID() + "\",\"role\":\"ADMINISTRADOR\"}").getBytes());

        assertThatThrownBy(() -> service.parse(parts[0] + "." + forgedPayload + "." + parts[2]))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void constructor_shortSecret_failsFast() {
        String shortSecret = Base64.getEncoder().encodeToString("short".getBytes());

        assertThatThrownBy(() -> service(shortSecret, Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("256 bits");
    }

    @Test
    void constructor_missingSecret_failsFast() {
        assertThatThrownBy(() -> service("", Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
    }

    private static JwtService service(String secret, Clock clock) {
        FleetsyncProperties.Jwt jwt = new FleetsyncProperties.Jwt(secret, Duration.ofMinutes(15), Duration.ofDays(7));
        FleetsyncProperties properties = new FleetsyncProperties(java.time.ZoneId.of("America/Lima"), jwt,
                null, null, null, null, null, null, null, null, "http://localhost:4200", Duration.ofMinutes(30), null);
        return new JwtService(properties, clock);
    }

    private static UserAccount user(RoleCode code) {
        Role role = new Role();
        role.setCode(code);
        UserAccount user = new UserAccount();
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        user.setRole(role);
        return user;
    }
}
