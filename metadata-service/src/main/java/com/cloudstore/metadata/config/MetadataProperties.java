package com.cloudstore.metadata.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * @param bucket         S3 bucket holding file contents
 * @param trashRetention how long trashed files are kept before purging
 * @param maxVersions    versions kept per file; older ones are pruned
 */
@ConfigurationProperties(prefix = "metadata")
public record MetadataProperties(String bucket, String region, String endpoint, long defaultQuotaBytes,
                                 Duration trashRetention, int maxVersions, String defaultBackend) {
}
