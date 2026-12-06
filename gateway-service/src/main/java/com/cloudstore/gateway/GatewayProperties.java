package com.cloudstore.gateway;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/**
 * @param jwtSecret   shared HMAC secret used to verify access tokens
 * @param publicPaths path patterns that do not need a token
 */
@ConfigurationProperties(prefix = "gateway")
public record GatewayProperties(String jwtSecret, Duration tokenTtl, List<String> publicPaths) {
}
