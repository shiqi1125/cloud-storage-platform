package com.cloudstore.common.storage;

import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Object keys are content-addressed per tenant: identical bytes uploaded
 * twice by the same tenant map to one object, which is what makes
 * deduplication and instant re-uploads possible. The object is deleted only
 * when no file or version references it any more.
 */
public final class StorageKeys {

    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");

    private StorageKeys() {
    }

    public static String contentKey(UUID tenantId, String sha256) {
        String h = sha256.toLowerCase(Locale.ROOT);
        if (!SHA256.matcher(h).matches()) {
            throw new IllegalArgumentException("not a hex SHA-256 digest: " + sha256);
        }
        // two-level fan-out keeps S3 prefixes spread out.
        return "t/" + tenantId + "/" + h.substring(0, 2) + "/" + h.substring(2, 4) + "/" + h;
    }
}
