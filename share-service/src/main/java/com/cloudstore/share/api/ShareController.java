package com.cloudstore.share.api;

import com.cloudstore.common.security.Role;
import com.cloudstore.common.tenant.TenantContext;
import com.cloudstore.common.web.RequireRole;
import com.cloudstore.share.api.Dtos.CreateShareRequest;
import com.cloudstore.share.api.Dtos.CreatedShare;
import com.cloudstore.share.api.Dtos.DownloadRequest;
import com.cloudstore.share.api.Dtos.DownloadUrl;
import com.cloudstore.share.api.Dtos.PublicShareView;
import com.cloudstore.share.api.Dtos.ShareView;
import com.cloudstore.share.api.Dtos.UpdateShareRequest;
import com.cloudstore.share.service.ShareService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class ShareController {

    private final ShareService shares;

    public ShareController(ShareService shares) {
        this.shares = shares;
    }

    @GetMapping("/downloads/{fileId}")
    public DownloadUrl download(@PathVariable UUID fileId) {
        return shares.download(TenantContext.tenantId(), fileId);
    }

    @PostMapping("/shares")
    @RequireRole(Role.MEMBER)
    @ResponseStatus(HttpStatus.CREATED)
    public CreatedShare create(@Valid @RequestBody CreateShareRequest req) {
        return shares.create(TenantContext.tenantId(), TenantContext.userId(), req);
    }

    @GetMapping("/shares")
    public List<ShareView> list(@RequestParam(required = false) UUID fileId) {
        return shares.list(TenantContext.tenantId(), fileId);
    }

    @PatchMapping("/shares/{id}")
    @RequireRole(Role.MEMBER)
    public ShareView update(@PathVariable UUID id, @Valid @RequestBody UpdateShareRequest req) {
        return shares.update(TenantContext.tenantId(), id, req);
    }

    @DeleteMapping("/shares/{id}")
    @RequireRole(Role.MEMBER)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@PathVariable UUID id) {
        shares.revoke(TenantContext.tenantId(), id);
    }

    // Public endpoints, reachable without a token (see gateway public-paths).

    @GetMapping("/shares/public/{token}")
    public PublicShareView resolve(@PathVariable String token) {
        return shares.resolve(token);
    }

    @PostMapping("/shares/public/{token}/download")
    public DownloadUrl publicDownload(@PathVariable String token, @RequestBody(required = false) DownloadRequest req) {
        return shares.publicDownload(token, req == null ? null : req.password());
    }
}
