package com.cloudstore.metadata.api;

import com.cloudstore.common.security.Role;
import com.cloudstore.common.tenant.TenantContext;
import com.cloudstore.common.web.RequireRole;
import com.cloudstore.metadata.api.Dtos.CreateFolderRequest;
import com.cloudstore.metadata.api.Dtos.FolderListing;
import com.cloudstore.metadata.api.Dtos.FolderView;
import com.cloudstore.metadata.api.Dtos.UpdateRequest;
import com.cloudstore.metadata.service.FolderService;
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
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/folders")
public class FolderController {

    private final FolderService folders;

    public FolderController(FolderService folders) {
        this.folders = folders;
    }

    @PostMapping
    @RequireRole(Role.MEMBER)
    @ResponseStatus(HttpStatus.CREATED)
    public FolderView create(@Valid @RequestBody CreateFolderRequest req) {
        return folders.create(TenantContext.tenantId(), TenantContext.userId(), req.name(), req.parentId());
    }

    /** Root listing. */
    @GetMapping("/root")
    public FolderListing root(@RequestParam(defaultValue = "0") int page,
                              @RequestParam(defaultValue = "100") int size,
                              @RequestParam(defaultValue = "name") String sort) {
        return folders.list(TenantContext.tenantId(), null, page, size, sort);
    }

    @GetMapping("/{id}")
    public FolderListing list(@PathVariable UUID id, @RequestParam(defaultValue = "0") int page,
                              @RequestParam(defaultValue = "100") int size,
                              @RequestParam(defaultValue = "name") String sort) {
        return folders.list(TenantContext.tenantId(), id, page, size, sort);
    }

    @PatchMapping("/{id}")
    @RequireRole(Role.MEMBER)
    public FolderView update(@PathVariable UUID id, @Valid @RequestBody UpdateRequest req) {
        return folders.update(TenantContext.tenantId(), id, req);
    }

    @DeleteMapping("/{id}")
    @RequireRole(Role.MEMBER)
    public Map<String, Integer> trash(@PathVariable UUID id) {
        return Map.of("trashedFiles", folders.trash(TenantContext.tenantId(), id));
    }

    @GetMapping("/{id}/breadcrumbs")
    public List<FolderView> breadcrumbs(@PathVariable UUID id) {
        return folders.breadcrumbs(TenantContext.tenantId(), id);
    }
}
