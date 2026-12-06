package com.cloudstore.gateway;

import com.cloudstore.common.security.JwtService;
import com.cloudstore.common.security.UserPrincipal;
import com.cloudstore.common.web.Headers;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Verifies the bearer token on every non-public route and forwards the
 * caller's identity to the services as trusted headers. Identity headers sent
 * by clients are always removed first so they cannot be spoofed.
 */
@Component
public class JwtAuthFilter implements GlobalFilter, Ordered {

    private final JwtService jwt;
    private final GatewayProperties props;
    private final AntPathMatcher matcher = new AntPathMatcher();

    public JwtAuthFilter(GatewayProperties props) {
        this.props = props;
        this.jwt = new JwtService(props.jwtSecret(), props.tokenTtl());
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String requestId = request.getHeaders().getFirst(Headers.REQUEST_ID);
        if (requestId == null) {
            requestId = UUID.randomUUID().toString();
        }
        final String rid = requestId;

        ServerHttpRequest.Builder builder = request.mutate().headers(h -> {
            h.remove(Headers.USER_ID);
            h.remove(Headers.TENANT_ID);
            h.remove(Headers.USER_EMAIL);
            h.remove(Headers.USER_ROLES);
            h.set(Headers.REQUEST_ID, rid);
        });

        String path = request.getPath().value();
        if (isPublic(path)) {
            return chain.filter(exchange.mutate().request(builder.build()).build());
        }

        String auth = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (auth == null || !auth.startsWith("Bearer ")) {
            return reject(exchange, rid, "missing bearer token");
        }
        UserPrincipal user;
        try {
            user = jwt.verify(auth.substring(7));
        } catch (JwtService.InvalidTokenException e) {
            return reject(exchange, rid, "invalid or expired token");
        }

        builder.headers(h -> {
            h.set(Headers.USER_ID, user.userId().toString());
            h.set(Headers.TENANT_ID, user.tenantId().toString());
            h.set(Headers.USER_EMAIL, user.email());
            h.set(Headers.USER_ROLES, user.roles().stream().map(Enum::name).collect(Collectors.joining(",")));
        });
        // the rate limiter keys on the tenant.
        exchange.getAttributes().put(TenantKeyResolver.TENANT_ATTR, user.tenantId().toString());
        return chain.filter(exchange.mutate().request(builder.build()).build());
    }

    private boolean isPublic(String path) {
        return props.publicPaths().stream().anyMatch(p -> matcher.match(p, path));
    }

    private Mono<Void> reject(ServerWebExchange exchange, String requestId, String message) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        response.getHeaders().set(Headers.REQUEST_ID, requestId);
        String body = "{\"code\":\"unauthorized\",\"message\":\"" + message + "\",\"requestId\":\"" + requestId + "\"}";
        DataBuffer buffer = response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        // before routing and before the rate limiter route filter.
        return -100;
    }
}
