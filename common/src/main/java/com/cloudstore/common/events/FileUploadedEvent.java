package com.cloudstore.common.events;

import java.time.Instant;
import java.util.UUID;

public record FileUploadedEvent(UUID tenantId, UUID fileId, String objectKey, String contentType,
                                long size, String sha256, Instant occurredAt) {
}
