package com.cloudstore.metadata.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "tenant_usage")
public class TenantUsage {

    @Id
    @Column(name = "tenant_id")
    private UUID tenantId;
    @Column(name = "used_bytes", nullable = false)
    private long usedBytes;
    @Column(name = "quota_bytes", nullable = false)
    private long quotaBytes;
    @Column(name = "file_count", nullable = false)
    private long fileCount;

    protected TenantUsage() {
    }

    public TenantUsage(UUID tenantId, long quotaBytes) {
        this.tenantId = tenantId;
        this.quotaBytes = quotaBytes;
    }

    public UUID getTenantId() { return tenantId; }
    public long getUsedBytes() { return usedBytes; }
    public long getQuotaBytes() { return quotaBytes; }
    public long getFileCount() { return fileCount; }
}
