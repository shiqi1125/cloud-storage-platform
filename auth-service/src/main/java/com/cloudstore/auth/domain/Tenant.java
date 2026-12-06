package com.cloudstore.auth.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tenants")
public class Tenant {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, unique = true)
    private String slug;

    @Column(name = "storage_class", nullable = false)
    private String storageClass;

    @Column(name = "quota_bytes", nullable = false)
    private long quotaBytes;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Tenant() {
    }

    public Tenant(String name, String slug, long quotaBytes) {
        this.id = UUID.randomUUID();
        this.name = name;
        this.slug = slug;
        this.storageClass = "STANDARD";
        this.quotaBytes = quotaBytes;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSlug() { return slug; }
    public String getStorageClass() { return storageClass; }
    public long getQuotaBytes() { return quotaBytes; }
    public Instant getCreatedAt() { return createdAt; }
}
