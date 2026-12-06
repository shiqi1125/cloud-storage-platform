package com.cloudstore.common.web;

import com.cloudstore.common.security.Role;
import com.cloudstore.common.security.UserPrincipal;
import com.cloudstore.common.tenant.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Builds the {@link TenantContext} from the identity headers added by the
 * gateway. Requests without them are anonymous; endpoints that need a caller
 * fail with 401 when they read the context.
 */
public class IdentityFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String userId = req.getHeader(Headers.USER_ID);
        String tenantId = req.getHeader(Headers.TENANT_ID);
        String requestId = req.getHeader(Headers.REQUEST_ID);
        try {
            if (userId != null && tenantId != null) {
                Set<Role> roles = parseRoles(req.getHeader(Headers.USER_ROLES));
                TenantContext.set(new UserPrincipal(UUID.fromString(userId), UUID.fromString(tenantId),
                        req.getHeader(Headers.USER_EMAIL), roles));
                MDC.put("tenantId", tenantId);
                MDC.put("userId", userId);
            }
            if (requestId != null) {
                MDC.put("requestId", requestId);
            }
            chain.doFilter(req, res);
        } finally {
            TenantContext.clear();
            MDC.clear();
        }
    }

    private static Set<Role> parseRoles(String header) {
        if (header == null || header.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(header.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(Role::valueOf)
                .collect(Collectors.toSet());
    }
}
