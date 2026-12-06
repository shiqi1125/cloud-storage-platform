package com.cloudstore.auth.service;

import com.cloudstore.auth.api.Dtos.CreateUserRequest;
import com.cloudstore.auth.api.Dtos.TenantView;
import com.cloudstore.auth.api.Dtos.UserView;
import com.cloudstore.auth.domain.Tenant;
import com.cloudstore.auth.domain.TenantRepository;
import com.cloudstore.auth.domain.User;
import com.cloudstore.auth.domain.UserRepository;
import com.cloudstore.common.security.Role;
import com.cloudstore.common.web.ApiException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class TenantService {

    private final TenantRepository tenants;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final TokenService tokens;

    public TenantService(TenantRepository tenants, UserRepository users, PasswordEncoder encoder,
                         TokenService tokens) {
        this.tenants = tenants;
        this.users = users;
        this.encoder = encoder;
        this.tokens = tokens;
    }

    @Transactional(readOnly = true)
    public TenantView get(UUID tenantId) {
        return view(tenants.findById(tenantId).orElseThrow(() -> ApiException.notFound("tenant")));
    }

    @Transactional
    public TenantView rename(UUID tenantId, String name) {
        Tenant t = tenants.findById(tenantId).orElseThrow(() -> ApiException.notFound("tenant"));
        t.setName(name);
        return view(t);
    }

    @Transactional(readOnly = true)
    public List<UserView> listUsers(UUID tenantId) {
        return users.findAllByTenantIdOrderByCreatedAt(tenantId).stream().map(TenantService::view).toList();
    }

    @Transactional
    public UserView createUser(UUID tenantId, CreateUserRequest req) {
        if (req.role() == Role.OWNER) {
            throw ApiException.badRequest("a tenant has exactly one owner");
        }
        if (users.existsByEmail(req.email().toLowerCase())) {
            throw ApiException.conflict("email already registered");
        }
        User u = users.save(new User(tenantId, req.email(), req.displayName(),
                encoder.encode(req.temporaryPassword()), req.role()));
        return view(u);
    }

    @Transactional
    public UserView changeRole(UUID tenantId, UUID userId, Role role) {
        User u = users.findByIdAndTenantId(userId, tenantId).orElseThrow(() -> ApiException.notFound("user"));
        if (u.getRole() == Role.OWNER || role == Role.OWNER) {
            throw ApiException.badRequest("ownership cannot be changed here");
        }
        u.setRole(role);
        // new role takes effect on the next token refresh at the latest.
        tokens.revokeAll(userId);
        return view(u);
    }

    @Transactional
    public void disable(UUID tenantId, UUID userId, UUID caller) {
        if (userId.equals(caller)) {
            throw ApiException.badRequest("cannot disable yourself");
        }
        User u = users.findByIdAndTenantId(userId, tenantId).orElseThrow(() -> ApiException.notFound("user"));
        if (u.getRole() == Role.OWNER) {
            throw ApiException.forbidden("the owner cannot be disabled");
        }
        u.setStatus(User.Status.DISABLED);
        tokens.revokeAll(userId);
    }

    @Transactional(readOnly = true)
    public UserView me(UUID userId) {
        return view(users.findById(userId).orElseThrow(() -> ApiException.notFound("user")));
    }

    static UserView view(User u) {
        return new UserView(u.getId(), u.getTenantId(), u.getEmail(), u.getDisplayName(), u.getRole(),
                u.getStatus().name(), u.getCreatedAt(), u.getLastLoginAt());
    }

    static TenantView view(Tenant t) {
        return new TenantView(t.getId(), t.getName(), t.getSlug(), t.getStorageClass(), t.getQuotaBytes(),
                t.getCreatedAt());
    }
}
