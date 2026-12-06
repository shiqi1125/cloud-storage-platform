package com.cloudstore.common.security;

import java.util.Set;
import java.util.UUID;

/** Identity carried in access tokens and forwarded by the gateway. */
public record UserPrincipal(UUID userId, UUID tenantId, String email, Set<Role> roles) {

    public boolean hasRole(Role required) {
        return roles.stream().anyMatch(r -> r.includes(required));
    }
}
