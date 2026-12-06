package com.cloudstore.auth.service;

import com.cloudstore.auth.api.Dtos.ChangePasswordRequest;
import com.cloudstore.auth.api.Dtos.LoginRequest;
import com.cloudstore.auth.api.Dtos.RegisterRequest;
import com.cloudstore.auth.api.Dtos.TokenResponse;
import com.cloudstore.auth.config.AuthProperties;
import com.cloudstore.auth.domain.Tenant;
import com.cloudstore.auth.domain.TenantRepository;
import com.cloudstore.auth.domain.User;
import com.cloudstore.auth.domain.UserRepository;
import com.cloudstore.common.security.Role;
import com.cloudstore.common.web.ApiException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class AuthService {

    // compared against when the email is unknown so timing does not reveal it.
    private static final String DUMMY_HASH = "$2a$12$C6UzMDM.H6dfI/f/IKcEeO5H2Hcb1hVq7J/T6l3Eq0E3sP7Xb4d6e";

    private final TenantRepository tenants;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final TokenService tokens;
    private final LoginThrottle throttle;
    private final AuthProperties props;

    public AuthService(TenantRepository tenants, UserRepository users, PasswordEncoder encoder,
                       TokenService tokens, LoginThrottle throttle, AuthProperties props) {
        this.tenants = tenants;
        this.users = users;
        this.encoder = encoder;
        this.tokens = tokens;
        this.throttle = throttle;
        this.props = props;
    }

    /** Creates a tenant together with its owner account. */
    @Transactional
    public TokenResponse register(RegisterRequest req) {
        if (tenants.existsBySlug(req.tenantSlug())) {
            throw ApiException.conflict("tenant slug already taken");
        }
        if (users.existsByEmail(req.email().toLowerCase())) {
            throw ApiException.conflict("email already registered");
        }
        Tenant tenant = tenants.save(new Tenant(req.tenantName(), req.tenantSlug(), props.defaultQuotaBytes()));
        User owner = users.save(new User(tenant.getId(), req.email(), req.displayName(),
                encoder.encode(req.password()), Role.OWNER));
        return tokens.issue(owner);
    }

    @Transactional
    public TokenResponse login(LoginRequest req) {
        String email = req.email().toLowerCase();
        throttle.checkAllowed(email);
        User user = users.findByEmail(email).orElse(null);
        boolean ok = encoder.matches(req.password(), user == null ? DUMMY_HASH : user.getPasswordHash());
        if (user == null || !ok || user.getStatus() != User.Status.ACTIVE) {
            throttle.recordFailure(email);
            throw ApiException.unauthorized("invalid email or password");
        }
        throttle.reset(email);
        user.setLastLoginAt(Instant.now());
        return tokens.issue(user);
    }

    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest req) {
        User user = users.findById(userId).orElseThrow(() -> ApiException.notFound("user"));
        if (!encoder.matches(req.currentPassword(), user.getPasswordHash())) {
            throw ApiException.forbidden("current password is wrong");
        }
        user.setPasswordHash(encoder.encode(req.newPassword()));
        // sign out every other session.
        tokens.revokeAll(userId);
    }
}
