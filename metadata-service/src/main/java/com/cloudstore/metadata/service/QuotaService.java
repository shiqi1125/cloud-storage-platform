package com.cloudstore.metadata.service;

import com.cloudstore.common.web.ApiException;
import com.cloudstore.metadata.api.Dtos.QuotaCheck;
import com.cloudstore.metadata.api.Dtos.QuotaView;
import com.cloudstore.metadata.config.MetadataProperties;
import com.cloudstore.metadata.domain.Repositories.TenantUsageRepository;
import com.cloudstore.metadata.domain.TenantUsage;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class QuotaService {

    private final TenantUsageRepository usage;
    private final MetadataProperties props;

    public QuotaService(TenantUsageRepository usage, MetadataProperties props) {
        this.usage = usage;
        this.props = props;
    }

    @Transactional
    public QuotaView view(UUID tenantId) {
        TenantUsage u = getOrCreate(tenantId);
        return new QuotaView(u.getUsedBytes(), u.getQuotaBytes(), u.getFileCount());
    }

    @Transactional
    public QuotaCheck check(UUID tenantId, long bytes) {
        TenantUsage u = getOrCreate(tenantId);
        return new QuotaCheck(u.getUsedBytes() + bytes <= u.getQuotaBytes(), u.getUsedBytes(), u.getQuotaBytes());
    }

    /**
     * Charges bytes to the tenant, failing if the quota would be exceeded.
     * The row lock serializes concurrent uploads of one tenant.
     */
    @Transactional
    public void charge(UUID tenantId, long bytes, long files) {
        TenantUsage u = usage.lockByTenantId(tenantId).orElseGet(() -> getOrCreate(tenantId));
        if (bytes > 0 && u.getUsedBytes() + bytes > u.getQuotaBytes()) {
            throw ApiException.quotaExceeded("storage quota exceeded");
        }
        usage.add(tenantId, bytes, files);
    }

    @Transactional
    public void release(UUID tenantId, long bytes, long files) {
        usage.add(tenantId, -bytes, -files);
    }

    private TenantUsage getOrCreate(UUID tenantId) {
        return usage.findById(tenantId)
                .orElseGet(() -> usage.save(new TenantUsage(tenantId, props.defaultQuotaBytes())));
    }
}
