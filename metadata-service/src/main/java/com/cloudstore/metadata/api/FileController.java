package com.cloudstore.metadata.api;

import com.cloudstore.common.security.Role;
import com.cloudstore.common.tenant.TenantContext;
import com.cloudstore.common.web.RequireRole;
import com.cloudstore.metadata.api.Dtos.CopyRequest;
import com.cloudstore.metadata.api.Dtos.FileView;
import com.cloudstore.metadata.api.Dtos.PageView;
import com.cloudstore.metadata.api.Dtos.UpdateRequest;
import com.cloudstore.metadata.api.Dtos.VersionView;
import com.cloudstore.metadata.service.FileService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/files")
public class FileController {

    private final FileService files;

    public FileController(FileService files) {
        this.files = files;
    }

    @GetMapping("/recent")
    public PageView<FileView> recent(@RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "50") int size) {
        return files.recent(TenantContext.tenantId(), page, size);
    }

    @GetMapping("/{id}")
    public FileView get(@PathVariable UUID id) {
        return files.get(TenantContext.tenantId(), id);
    }

    @PatchMapping("/{id}")
    @RequireRole(Role.MEMBER)
    public FileView update(@PathVariable UUID id, @Valid @RequestBody UpdateRequest req) {
        return files.update(TenantContext.tenantId(), id, req);
    }

    @DeleteMapping("/{id}")
    @RequireRole(Role.MEMBER)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void trash(@PathVariable UUID id) {
        files.trash(TenantContext.tenantId(), id);
    }

    @PostMapping("/{id}/copy")
    @RequireRole(Role.MEMBER)
    @ResponseStatus(HttpStatus.CREATED)
    public FileView copy(@PathVariable UUID id, @Valid @RequestBody CopyRequest req) {
        return files.copy(TenantContext.tenantId(), TenantContext.userId(), id, req);
    }

    @GetMapping("/{id}/versions")
    public List<VersionView> versions(@PathVariable UUID id) {
        return files.versions(TenantContext.tenantId(), id);
    }

    @PostMapping("/{id}/versions/{version}/restore")
    @RequireRole(Role.MEMBER)
    public FileView restoreVersion(@PathVariable UUID id, @PathVariable int version) {
        return files.restoreVersion(TenantContext.tenantId(), TenantContext.userId(), id, version);
    }
}
