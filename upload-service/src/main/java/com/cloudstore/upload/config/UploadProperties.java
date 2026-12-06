package com.cloudstore.upload.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.time.Duration;

/**
 * @param partSizing  "fixed" or "adaptive" (see {@code PartSizingFactory})
 * @param sessionTtl  how long an unfinished upload can be resumed
 * @param presignTtl  lifetime of each presigned part URL
 */
@ConfigurationProperties(prefix = "upload")
public record UploadProperties(String bucket, String region, String endpoint, String metadataUrl,
                               String partSizing, DataSize fixedPartSize, DataSize minPartSize,
                               int maxParts, DataSize maxFileSize, Duration sessionTtl, Duration presignTtl,
                               Duration lockLease) {
}
