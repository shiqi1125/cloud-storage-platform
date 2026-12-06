package com.cloudstore.metadata.api;

import com.cloudstore.metadata.api.Dtos.FileView;
import com.cloudstore.metadata.api.Dtos.QuotaCheck;
import com.cloudstore.metadata.api.Dtos.RegisterFileRequest;
import com.cloudstore.metadata.service.FileService;
import com.cloudstore.metadata.service.QuotaService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

/**
 * Service-to-service API. Not routed by the gateway and blocked from
 * outside the cluster by a NetworkPolicy (see the Helm chart).
 */
@RestController
@RequestMapping("/internal")
public class InternalController {

    private final FileService files;
    private final QuotaService quota;

    public InternalController(FileService files, QuotaService quota) {
        this.files = files;
        this.quota = quota;
    }

    @PostMapping("/files")
    public FileView register(@Valid @RequestBody RegisterFileRequest req) {
        return files.register(req);
    }

    @GetMapping("/tenants/{tenantId}/files/{fileId}")
    public FileView file(@PathVariable UUID tenantId, @PathVariable UUID fileId) {
        return files.get(tenantId, fileId);
    }

    @GetMapping("/tenants/{tenantId}/objects")
    public ResponseEntity<Map<String, String>> objectByHash(@PathVariable UUID tenantId,
                                                            @RequestParam String sha256) {
        return files.findObjectByHash(tenantId, sha256.toLowerCase())
                .map(key -> ResponseEntity.ok(Map.of("objectKey", key)))
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/tenants/{tenantId}/quota/check")
    public QuotaCheck checkQuota(@PathVariable UUID tenantId, @RequestParam long bytes) {
        return quota.check(tenantId, bytes);
    }
}
