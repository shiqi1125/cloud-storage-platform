package com.cloudstore.common.tenant;

import com.cloudstore.common.security.UserPrincipal;
import com.cloudstore.common.web.ApiException;

import java.util.UUID;

/** Request-scoped identity of the caller. Set by {@code IdentityFilter}. */
public final class TenantContext {

    private static final ThreadLocal<UserPrincipal> CURRENT = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(UserPrincipal principal) {
        CURRENT.set(principal);
    }

    public static void clear() {
        CURRENT.remove();
    }

    public static UserPrincipal principal() {
        UserPrincipal p = CURRENT.get();
        if (p == null) {
            throw ApiException.unauthorized("no authenticated caller");
        }
        return p;
    }

    public static UUID tenantId() {
        return principal().tenantId();
    }

    public static UUID userId() {
        return principal().userId();
    }
}
