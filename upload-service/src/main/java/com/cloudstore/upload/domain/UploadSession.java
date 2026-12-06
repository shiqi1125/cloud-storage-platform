package com.cloudstore.upload.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * An in-flight multipart upload. Lives in Redis with a TTL; completed parts
 * are kept in a separate Redis hash so parallel part confirmations never
 * overwrite each other.
 */
public record UploadSession(UUID uploadId, UUID tenantId, UUID userId, UUID folderId, String fileName,
                            String contentType, long size, String sha256, boolean overwrite,
                            String objectKey, String s3UploadId, long partSize, int partCount,
                            UploadState state, Instant createdAt, Instant expiresAt) {

    public UploadSession withState(UploadState newState) {
        return new UploadSession(uploadId, tenantId, userId, folderId, fileName, contentType, size, sha256,
                overwrite, objectKey, s3UploadId, partSize, partCount, newState, createdAt, expiresAt);
    }

    /** Expected size of a part; only the last part may be shorter. */
    public long expectedPartSize(int partNumber) {
        if (partNumber < 1 || partNumber > partCount) {
            throw new IllegalArgumentException("part " + partNumber + " out of range 1.." + partCount);
        }
        return partNumber < partCount ? partSize : size - partSize * (partCount - 1L);
    }
}
