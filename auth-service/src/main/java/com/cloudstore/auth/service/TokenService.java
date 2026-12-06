package com.cloudstore.auth.service;

import com.cloudstore.auth.api.Dtos.TokenResponse;
import com.cloudstore.auth.config.AuthProperties;
import com.cloudstore.auth.domain.RefreshToken;
import com.cloudstore.auth.domain.RefreshTokenRepository;
import com.cloudstore.auth.domain.User;
import com.cloudstore.auth.domain.UserRepository;
import com.cloudstore.common.security.JwtService;
import com.cloudstore.common.security.UserPrincipal;
import com.cloudstore.common.web.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;

@Service
public class TokenService {

    private static final Logger log = LoggerFactory.getLogger(TokenService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final JwtService jwt;
    private final RefreshTokenRepository refreshTokens;
    private final UserRepository users;
    private final AuthProperties props;

    public TokenService(JwtService jwt, RefreshTokenRepository refreshTokens, UserRepository users,
                        AuthProperties props) {
        this.jwt = jwt;
        this.refreshTokens = refreshTokens;
        this.users = users;
        this.props = props;
    }

    /** Access token plus a refresh token that starts a new family. */
    @Transactional
    public TokenResponse issue(User user) {
        return issue(user, UUID.randomUUID());
    }

    private TokenResponse issue(User user, UUID family) {
        String access = jwt.issue(new UserPrincipal(user.getId(), user.getTenantId(), user.getEmail(),
                Set.of(user.getRole())));
        String refresh = randomToken();
        refreshTokens.save(new RefreshToken(user.getId(), family, sha256(refresh),
                Instant.now().plus(props.refreshTokenTtl())));
        return TokenResponse.bearer(access, refresh, jwt.ttl().toSeconds());
    }

    /**
     * Rotates a refresh token. Presenting a token that was already rotated
     * means it leaked, so the whole family is revoked.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public TokenResponse refresh(String presented) {
        Instant now = Instant.now();
        RefreshToken token = refreshTokens.findByTokenHash(sha256(presented))
                .orElseThrow(() -> ApiException.unauthorized("unknown refresh token"));
        if (token.getRevokedAt() != null) {
            int n = refreshTokens.revokeFamily(token.getFamilyId(), now);
            log.warn("refresh token reuse detected user={} family={} revoked={}",
                    token.getUserId(), token.getFamilyId(), n);
            throw ApiException.unauthorized("refresh token reused");
        }
        if (!token.isActive(now)) {
            throw ApiException.unauthorized("refresh token expired");
        }
        User user = users.findById(token.getUserId())
                .filter(u -> u.getStatus() == User.Status.ACTIVE)
                .orElseThrow(() -> ApiException.unauthorized("account disabled"));
        token.revoke(now);
        return issue(user, token.getFamilyId());
    }

    @Transactional
    public void revoke(String presented) {
        refreshTokens.findByTokenHash(sha256(presented))
                .ifPresent(t -> refreshTokens.revokeFamily(t.getFamilyId(), Instant.now()));
    }

    @Transactional
    public void revokeAll(UUID userId) {
        refreshTokens.revokeAllForUser(userId, Instant.now());
    }

    @Scheduled(cron = "0 17 3 * * *")
    @Transactional
    public void purgeExpired() {
        int n = refreshTokens.deleteExpiredBefore(Instant.now().minus(Duration.ofDays(7)));
        log.info("purged {} expired refresh tokens", n);
    }

    private static String randomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
