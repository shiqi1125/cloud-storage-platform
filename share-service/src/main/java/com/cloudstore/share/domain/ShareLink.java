package com.cloudstore.share.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "share_links")
public class ShareLink {

    public enum Permission { VIEW, DOWNLOAD }

    @Id
    private UUID id;
    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;
    @Column(name = "file_id", nullable = false)
    private UUID fileId;
    @Column(name = "token_hash", nullable = false, unique = true)
    private String tokenHash;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Permission permission;
    @Column(name = "password_hash")
    private String passwordHash;
    @Column(name = "expires_at")
    private Instant expiresAt;
    @Column(name = "max_downloads")
    private Integer maxDownloads;
    @Column(name = "download_count", nullable = false)
    private int downloadCount;
    @Column(name = "created_by", nullable = false)
    private UUID createdBy;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected ShareLink() {
    }

    public ShareLink(UUID tenantId, UUID fileId, String tokenHash, Permission permission, String passwordHash,
                     Instant expiresAt, Integer maxDownloads, UUID createdBy) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.fileId = fileId;
        this.tokenHash = tokenHash;
        this.permission = permission;
        this.passwordHash = passwordHash;
        this.expiresAt = expiresAt;
        this.maxDownloads = maxDownloads;
        this.createdBy = createdBy;
        this.createdAt = Instant.now();
    }

    public boolean isUsable(Instant now) {
        return revokedAt == null
                && (expiresAt == null || now.isBefore(expiresAt))
                && (maxDownloads == null || downloadCount < maxDownloads);
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getFileId() { return fileId; }
    public Permission getPermission() { return permission; }
    public String getPasswordHash() { return passwordHash; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
    public Integer getMaxDownloads() { return maxDownloads; }
    public void setMaxDownloads(Integer maxDownloads) { this.maxDownloads = maxDownloads; }
    public int getDownloadCount() { return downloadCount; }
    public UUID getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getRevokedAt() { return revokedAt; }
    public void revoke() { this.revokedAt = Instant.now(); }
}
