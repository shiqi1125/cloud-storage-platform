package com.cloudstore.upload.api;

import com.cloudstore.common.security.Role;
import com.cloudstore.common.web.RequireRole;
import com.cloudstore.upload.api.Dtos.ConfirmPartRequest;
import com.cloudstore.upload.api.Dtos.InitRequest;
import com.cloudstore.upload.api.Dtos.InitResponse;
import com.cloudstore.upload.api.Dtos.PartUrl;
import com.cloudstore.upload.api.Dtos.PartUrlRequest;
import com.cloudstore.upload.api.Dtos.StatusView;
import com.cloudstore.upload.service.UploadService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/uploads")
@RequireRole(Role.MEMBER)
public class UploadController {

    private final UploadService uploads;

    public UploadController(UploadService uploads) {
        this.uploads = uploads;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public InitResponse init(@Valid @RequestBody InitRequest req) {
        return uploads.init(req);
    }

    @GetMapping
    public List<StatusView> open() {
        return uploads.openUploads();
    }

    @GetMapping("/{id}")
    public StatusView status(@PathVariable UUID id) {
        return uploads.status(id);
    }

    @PostMapping("/{id}/parts/urls")
    public List<PartUrl> partUrls(@PathVariable UUID id, @Valid @RequestBody PartUrlRequest req) {
        return uploads.partUrls(id, req.partNumbers());
    }

    @PutMapping("/{id}/parts/{partNumber}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirmPart(@PathVariable UUID id, @PathVariable int partNumber,
                            @Valid @RequestBody ConfirmPartRequest req) {
        uploads.confirmPart(id, partNumber, req);
    }

    @PostMapping("/{id}/complete")
    public Map<String, Object> complete(@PathVariable UUID id) {
        return uploads.complete(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void abort(@PathVariable UUID id) {
        uploads.abort(id);
    }
}
