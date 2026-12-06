package com.cloudstore.common.security;

/**
 * Tenant-scoped roles, ordered from most to least privileged. A role
 * implies every role below it.
 */
public enum Role {
    OWNER,
    ADMIN,
    MEMBER,
    VIEWER;

    public boolean includes(Role other) {
        return this.ordinal() <= other.ordinal();
    }
}
