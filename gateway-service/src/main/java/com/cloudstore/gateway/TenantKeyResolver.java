package com.cloudstore.gateway;

import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;

/**
 * Rate-limit key: the caller's tenant for authenticated requests, the client
 * address for public ones (login, share links).
 */
@Component("tenantKeyResolver")
public class TenantKeyResolver implements KeyResolver {

    static final String TENANT_ATTR = "cloudstore.tenantId";

    @Override
    public Mono<String> resolve(ServerWebExchange exchange) {
        String tenant = exchange.getAttribute(TENANT_ATTR);
        if (tenant != null) {
            return Mono.just("tenant:" + tenant);
        }
        InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
        String forwarded = exchange.getRequest().getHeaders().getFirst("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            // behind the ALB the left-most entry is the client.
            return Mono.just("ip:" + forwarded.split(",")[0].trim());
        }
        return Mono.just("ip:" + (remote == null ? "unknown" : remote.getAddress().getHostAddress()));
    }
}
