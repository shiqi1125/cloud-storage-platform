package com.cloudstore.common.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.crypto.SecretKey;

/**
 * Issues and verifies HMAC-signed access tokens. The auth service issues
 * tokens; the gateway verifies them and forwards the identity to the
 * services as headers.
 */
public class JwtService {

    private static final String ISSUER = "cloudstore-auth";

    private final SecretKey key;
    private final Duration ttl;
    private final Clock clock;

    public JwtService(String secret, Duration ttl) {
        this(secret, ttl, Clock.systemUTC());
    }

    public JwtService(String secret, Duration ttl, Clock clock) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalArgumentException("JWT secret must be at least 256 bits");
        }
        this.key = Keys.hmacShaKeyFor(bytes);
        this.ttl = ttl;
        this.clock = clock;
    }

    public String issue(UserPrincipal user) {
        Instant now = clock.instant();
        return Jwts.builder()
                .issuer(ISSUER)
                .subject(user.userId().toString())
                .claim("tid", user.tenantId().toString())
                .claim("email", user.email())
                .claim("roles", user.roles().stream().map(Enum::name).toList())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(ttl)))
                .id(UUID.randomUUID().toString())
                .signWith(key)
                .compact();
    }

    /** Returns the principal, or throws {@link InvalidTokenException}. */
    public UserPrincipal verify(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .requireIssuer(ISSUER)
                    .clock(() -> Date.from(clock.instant()))
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            @SuppressWarnings("unchecked")
            List<String> roles = claims.get("roles", List.class);
            Set<Role> parsed = roles.stream().map(Role::valueOf).collect(Collectors.toSet());
            return new UserPrincipal(
                    UUID.fromString(claims.getSubject()),
                    UUID.fromString(claims.get("tid", String.class)),
                    claims.get("email", String.class),
                    parsed);
        } catch (JwtException | IllegalArgumentException | NullPointerException e) {
            throw new InvalidTokenException("invalid access token", e);
        }
    }

    public Duration ttl() {
        return ttl;
    }

    public static class InvalidTokenException extends RuntimeException {
        public InvalidTokenException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
