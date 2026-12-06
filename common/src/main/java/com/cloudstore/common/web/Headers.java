package com.cloudstore.common.web;

/**
 * Identity headers set by the gateway after verifying the access token.
 * The gateway strips any client-supplied copies, so services can trust them.
 */
public final class Headers {
    public static final String USER_ID = "X-User-Id";
    public static final String TENANT_ID = "X-Tenant-Id";
    public static final String USER_EMAIL = "X-User-Email";
    public static final String USER_ROLES = "X-User-Roles";
    public static final String REQUEST_ID = "X-Request-Id";

    private Headers() {
    }
}
