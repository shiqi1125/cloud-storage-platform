package com.cloudstore.common.web;

import java.time.Instant;
import java.util.Map;

/** JSON error body returned by every service. */
public record ApiError(String code, String message, String requestId, Instant timestamp,
                       Map<String, String> fields) {

    public static ApiError of(String code, String message, String requestId) {
        return new ApiError(code, message, requestId, Instant.now(), Map.of());
    }
}
