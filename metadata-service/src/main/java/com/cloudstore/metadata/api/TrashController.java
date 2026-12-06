package com.cloudstore.metadata.api;

import com.cloudstore.common.security.Role;
import com.cloudstore.common.tenant.TenantContext;
import com.cloudstore.common.web.RequireRole;
import com.cloudstore.metadata.api.Dtos.FileView;
import com.cloudstore.metadata.api.Dtos.PageView;
import com.cloudstore.metadata.api.Dtos.QuotaView;
import com.cloudstore.metadata.service.QuotaService;
import com.cloudstore.metadata.service.TrashService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
public class TrashController {

    private final TrashService trash;
    private final QuotaService quota;

    public TrashController(TrashService trash, QuotaService quota) {
        this.trash = trash;
        this.quota = quota;
    }

    @GetMapping("/trash")
    public PageView<FileView> list(@RequestParam(defaultValue = "0") int page,
                                   @RequestParam(defaultValue = "50") int size) {
        return trash.list(TenantContext.tenantId(), page, size);
    }

    @PostMapping("/trash/{fileId}/restore")
    @RequireRole(Role.MEMBER)
    public FileView restore(@PathVariable UUID fileId) {
        return trash.restore(TenantContext.tenantId(), fileId);
    }

    @DeleteMapping("/trash/{fileId}")
    @RequireRole(Role.MEMBER)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void purge(@PathVariable UUID fileId) {
        trash.purge(TenantContext.tenantId(), fileId);
    }

    @DeleteMapping("/trash")
    @RequireRole(Role.ADMIN)
    public Map<String, Integer> empty() {
        return Map.of("purgedFiles", trash.empty(TenantContext.tenantId()));
    }

    @GetMapping("/quota")
    public QuotaView quota() {
        return quota.view(TenantContext.tenantId());
    }
}
