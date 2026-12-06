package com.cloudstore.metadata.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "folders")
public class Folder {

    @Id
    private UUID id;
    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;
    @Column(name = "parent_id")
    private UUID parentId;
    @Column(nullable = false)
    private String name;
    @Column(nullable = false)
    private String path;
    @Column(name = "created_by", nullable = false)
    private UUID createdBy;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected Folder() {
    }

    public Folder(UUID tenantId, Folder parent, String name, UUID createdBy) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.parentId = parent == null ? null : parent.getId();
        this.name = name;
        this.path = childPath(parent == null ? "" : parent.getPath(), name);
        this.createdBy = createdBy;
        this.createdAt = Instant.now();
    }

    public static String childPath(String parentPath, String name) {
        return (parentPath.endsWith("/") ? parentPath : parentPath + "/") + name;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getParentId() { return parentId; }
    public void setParentId(UUID parentId) { this.parentId = parentId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getPath() { return path; }
    public void setPath(String path) { this.path = path; }
    public UUID getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getDeletedAt() { return deletedAt; }
    public void setDeletedAt(Instant deletedAt) { this.deletedAt = deletedAt; }
}
