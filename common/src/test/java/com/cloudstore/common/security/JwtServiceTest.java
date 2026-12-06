package com.cloudstore.common.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-123";

    private final UserPrincipal user = new UserPrincipal(UUID.randomUUID(), UUID.randomUUID(),
            "ana@example.com", Set.of(Role.ADMIN));

    @Test
    void roundTrip() {
        JwtService jwt = new JwtService(SECRET, Duration.ofMinutes(15));
        UserPrincipal parsed = jwt.verify(jwt.issue(user));
        assertThat(parsed).isEqualTo(user);
        assertThat(parsed.hasRole(Role.MEMBER)).isTrue();
        assertThat(parsed.hasRole(Role.OWNER)).isFalse();
    }

    @Test
    void rejectsExpiredToken() {
        Instant issued = Instant.parse("2026-01-01T00:00:00Z");
        JwtService issuer = new JwtService(SECRET, Duration.ofMinutes(15), Clock.fixed(issued, ZoneOffset.UTC));
        JwtService later = new JwtService(SECRET, Duration.ofMinutes(15),
                Clock.fixed(issued.plus(Duration.ofHours(1)), ZoneOffset.UTC));
        String token = issuer.issue(user);
        assertThatThrownBy(() -> later.verify(token)).isInstanceOf(JwtService.InvalidTokenException.class);
    }

    @Test
    void rejectsForeignSignature() {
        String token = new JwtService("another-secret-another-secret-another-1", Duration.ofMinutes(5)).issue(user);
        assertThatThrownBy(() -> new JwtService(SECRET, Duration.ofMinutes(5)).verify(token))
                .isInstanceOf(JwtService.InvalidTokenException.class);
    }

    @Test
    void rejectsShortSecret() {
        assertThatThrownBy(() -> new JwtService("short", Duration.ofMinutes(5)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
