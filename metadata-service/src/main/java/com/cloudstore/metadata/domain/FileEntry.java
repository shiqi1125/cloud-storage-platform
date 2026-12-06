package com.cloudstore.metadata.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "files")
public class FileEntry {

    public enum Status { ACTIVE, TRASHED }

    @Id
    private UUID id;
    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;
    @Column(name = "folder_id")
    private UUID folderId;
    @Column(name = "folder_path", nullable = false)
    private String folderPath;
    @Column(nullable = false)
    private String name;
    @Column(name = "content_type", nullable = false)
    private String contentType;
    @Column(name = "size_bytes", nullable = false)
    private long size;
    @Column(nullable = false)
    private String sha256;
    @Column(name = "object_key", nullable = false)
    private String objectKey;
    @Column(name = "storage_backend", nullable = false)
    private String storageBackend;
    @Column(nullable = false)
    private int version;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;
    @Column(name = "created_by", nullable = false)
    private UUID createdBy;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected FileEntry() {
    }

    public FileEntry(UUID id, UUID tenantId, Folder folder, String name, String contentType, long size,
                     String sha256, String objectKey, String storageBackend, UUID createdBy) {
        this.id = id;
        this.tenantId = tenantId;
        this.folderId = folder == null ? null : folder.getId();
        this.folderPath = folder == null ? "/" : folder.getPath();
        this.name = name;
        this.contentType = contentType;
        this.size = size;
        this.sha256 = sha256;
        this.objectKey = objectKey;
        this.storageBackend = storageBackend;
        this.version = 1;
        this.status = Status.ACTIVE;
        this.createdBy = createdBy;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    /** Points the file at new content and bumps the version. */
    public void newVersion(long size, String sha256, String objectKey, String contentType) {
        this.size = size;
        this.sha256 = sha256;
        this.objectKey = objectKey;
        this.contentType = contentType;
        this.version++;
        touch();
    }

    public void trash() {
        status = Status.TRASHED;
        deletedAt = Instant.now();
        touch();
    }

    public void restore() {
        status = Status.ACTIVE;
        deletedAt = null;
        touch();
    }

    public void moveTo(Folder folder) {
        this.folderId = folder == null ? null : folder.getId();
        this.folderPath = folder == null ? "/" : folder.getPath();
        touch();
    }

    public void touch() {
        updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getFolderId() { return folderId; }
    public String getFolderPath() { return folderPath; }
    public void setFolderPath(String folderPath) { this.folderPath = folderPath; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; touch(); }
    public String getContentType() { return contentType; }
    public long getSize() { return size; }
    public String getSha256() { return sha256; }
    public String getObjectKey() { return objectKey; }
    public String getStorageBackend() { return storageBackend; }
    public int getVersion() { return version; }
    public Status getStatus() { return status; }
    public UUID getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getDeletedAt() { return deletedAt; }
}
