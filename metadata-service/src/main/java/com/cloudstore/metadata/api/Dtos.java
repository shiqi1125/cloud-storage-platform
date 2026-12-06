package com.cloudstore.metadata.api;

import com.cloudstore.metadata.domain.FileEntry;
import com.cloudstore.metadata.domain.FileVersion;
import com.cloudstore.metadata.domain.Folder;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class Dtos {

    /** Names may not contain slashes or be "." / "..". */
    public static final String NAME_PATTERN = "^(?!\\.{1,2}$)[^/\\\\\\x00]{1,255}$";

    private Dtos() {
    }

    public record CreateFolderRequest(@NotBlank @Pattern(regexp = NAME_PATTERN) String name, UUID parentId) {
    }

    /** Rename and/or move. A null field means unchanged; moveToRoot moves to the root. */
    public record UpdateRequest(@Pattern(regexp = NAME_PATTERN) String name, UUID parentId, boolean moveToRoot) {
    }

    public record CopyRequest(UUID targetFolderId, @Pattern(regexp = NAME_PATTERN) String name) {
    }

    public record FolderView(UUID id, UUID parentId, String name, String path, Instant createdAt) {
        public static FolderView of(Folder f) {
            return new FolderView(f.getId(), f.getParentId(), f.getName(), f.getPath(), f.getCreatedAt());
        }
    }

    public record FileView(UUID id, UUID folderId, String folderPath, String name, String contentType, long size,
                           String sha256, int version, String status, Instant createdAt, Instant updatedAt,
                           Instant deletedAt) {
        public static FileView of(FileEntry f) {
            return new FileView(f.getId(), f.getFolderId(), f.getFolderPath(), f.getName(), f.getContentType(),
                    f.getSize(), f.getSha256(), f.getVersion(), f.getStatus().name(), f.getCreatedAt(),
                    f.getUpdatedAt(), f.getDeletedAt());
        }
    }

    public record VersionView(int version, long size, String sha256, UUID createdBy, Instant createdAt,
                              boolean current) {
        public static VersionView of(FileVersion v) {
            return new VersionView(v.getVersion(), v.getSize(), v.getSha256(), v.getCreatedBy(), v.getCreatedAt(),
                    false);
        }
    }

    public record FolderListing(FolderView folder, List<FolderView> folders, List<FileView> files, int page,
                                int size, long totalFiles) {
    }

    public record PageView<T>(List<T> items, int page, int size, long total) {
    }

    public record QuotaView(long usedBytes, long quotaBytes, long fileCount) {
    }

    /** Sent by upload-service once all bytes are in object storage. */
    public record RegisterFileRequest(@NotNull UUID tenantId, @NotNull UUID userId, UUID folderId,
                                      @NotBlank @Pattern(regexp = NAME_PATTERN) String name,
                                      @NotBlank @Size(max = 255) String contentType,
                                      @PositiveOrZero long size,
                                      @NotBlank @Pattern(regexp = "[0-9a-f]{64}") String sha256,
                                      @NotBlank String objectKey, @NotBlank String storageBackend,
                                      boolean overwrite) {
    }

    public record QuotaCheck(boolean allowed, long usedBytes, long quotaBytes) {
    }
}
