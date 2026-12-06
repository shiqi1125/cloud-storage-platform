package com.cloudstore.metadata.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "file_versions")
public class FileVersion {

    @Id
    private UUID id;
    @Column(name = "file_id", nullable = false)
    private UUID fileId;
    @Column(nullable = false)
    private int version;
    @Column(name = "object_key", nullable = false)
    private String objectKey;
    @Column(name = "size_bytes", nullable = false)
    private long size;
    @Column(nullable = false)
    private String sha256;
    @Column(name = "created_by", nullable = false)
    private UUID createdBy;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected FileVersion() {
    }

    public static FileVersion snapshot(FileEntry f, UUID by) {
        FileVersion v = new FileVersion();
        v.id = UUID.randomUUID();
        v.fileId = f.getId();
        v.version = f.getVersion();
        v.objectKey = f.getObjectKey();
        v.size = f.getSize();
        v.sha256 = f.getSha256();
        v.createdBy = by;
        v.createdAt = Instant.now();
        return v;
    }

    public UUID getId() { return id; }
    public UUID getFileId() { return fileId; }
    public int getVersion() { return version; }
    public String getObjectKey() { return objectKey; }
    public long getSize() { return size; }
    public String getSha256() { return sha256; }
    public UUID getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
}
