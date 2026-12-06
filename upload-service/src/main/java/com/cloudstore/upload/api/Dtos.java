package com.cloudstore.upload.api;

import com.cloudstore.upload.domain.UploadState;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class Dtos {

    private Dtos() {
    }

    public record InitRequest(@NotBlank @Size(max = 255) String fileName,
                              @Size(max = 255) String contentType,
                              @PositiveOrZero long size,
                              @NotBlank @Pattern(regexp = "[0-9a-fA-F]{64}") String sha256,
                              UUID folderId,
                              boolean overwrite) {
    }

    /**
     * Either an open upload to send parts to, or (deduplicated) the
     * registered file right away with no bytes to send.
     */
    public record InitResponse(UUID uploadId, UploadState state, boolean deduplicated, boolean resumed,
                               long partSize, int partCount, List<Integer> completedParts,
                               Instant expiresAt, Map<String, Object> file) {
    }

    public record StatusView(UUID uploadId, String fileName, long size, UploadState state, long partSize,
                             int partCount, List<Integer> completedParts, List<Integer> missingParts,
                             long uploadedBytes, Instant expiresAt) {
    }

    public record PartUrlRequest(@NotEmpty @Size(max = 100) List<@Positive Integer> partNumbers) {
    }

    /** Headers must be sent exactly as given, including the part's SHA-256. */
    public record PartUrl(int partNumber, String url, long size, Map<String, List<String>> headers,
                          Instant expiresAt) {
    }

    public record ConfirmPartRequest(@NotBlank String etag, @NotBlank String checksumSha256,
                                     @PositiveOrZero long size) {
    }
}
