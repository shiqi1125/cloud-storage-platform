package com.cloudstore.common.events;

import java.time.Instant;
import java.util.UUID;

/** Text pulled out of a file; {@code text} is truncated to a size limit. */
public record FileContentExtractedEvent(UUID tenantId, UUID fileId, String text, String language,
                                        boolean truncated, Instant extractedAt) {
}
