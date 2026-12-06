package com.cloudstore.share.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * @param publicBaseUrl base of the links handed to users, e.g. https://files.example.com/s/
 * @param downloadUrlTtl lifetime of presigned download URLs
 */
@ConfigurationProperties(prefix = "share")
public record ShareProperties(String bucket, String region, String endpoint, String metadataUrl,
                              String publicBaseUrl, Duration downloadUrlTtl, Duration maxLinkLifetime,
                              int maxPasswordAttempts) {
}
