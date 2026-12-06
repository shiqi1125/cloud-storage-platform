package com.cloudstore.share.api;

import com.cloudstore.share.domain.ShareLink;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class Dtos {

    private Dtos() {
    }

    public record CreateShareRequest(@NotNull UUID fileId, ShareLink.Permission permission,
                                     @Positive @Max(8760) Integer expiresInHours,
                                     @Size(min = 6, max = 128) String password,
                                     @Positive Integer maxDownloads) {
    }

    public record UpdateShareRequest(@Positive @Max(8760) Integer expiresInHours, @Positive Integer maxDownloads) {
    }

    /** The token appears only in the response to create; only its hash is stored. */
    public record CreatedShare(UUID id, String url, String token, Instant expiresAt) {
    }

    public record ShareView(UUID id, UUID fileId, String permission, boolean passwordProtected, Instant expiresAt,
                            Integer maxDownloads, int downloadCount, Instant createdAt, boolean active) {
        public static ShareView of(ShareLink s, Instant now) {
            return new ShareView(s.getId(), s.getFileId(), s.getPermission().name(), s.getPasswordHash() != null,
                    s.getExpiresAt(), s.getMaxDownloads(), s.getDownloadCount(), s.getCreatedAt(), s.isUsable(now));
        }
    }

    public record PublicShareView(String fileName, long size, String contentType, boolean passwordRequired,
                                  boolean downloadAllowed, Instant expiresAt) {
    }

    public record DownloadRequest(String password) {
    }

    public record DownloadUrl(String url, Instant expiresAt) {
    }
}
