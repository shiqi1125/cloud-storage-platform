package com.cloudstore.upload.client;

import com.cloudstore.common.web.ApiException;
import com.cloudstore.upload.config.UploadProperties;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Calls metadata-service's internal API. */
@Component
public class MetadataClient {

    private static final ParameterizedTypeReference<Map<String, Object>> MAP = new ParameterizedTypeReference<>() {
    };

    private final RestClient http;

    public MetadataClient(UploadProperties props) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.http = RestClient.builder().baseUrl(props.metadataUrl()).requestFactory(factory).build();
    }

    public record QuotaCheck(boolean allowed, long usedBytes, long quotaBytes) {
    }

    public record RegisterFile(UUID tenantId, UUID userId, UUID folderId, String name, String contentType,
                               long size, String sha256, String objectKey, String storageBackend,
                               boolean overwrite) {
    }

    public Optional<String> existingObject(UUID tenantId, String sha256) {
        try {
            Map<String, Object> body = http.get()
                    .uri("/internal/tenants/{t}/objects?sha256={h}", tenantId, sha256)
                    .retrieve().body(MAP);
            return Optional.ofNullable(body).map(b -> (String) b.get("objectKey"));
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        }
    }

    public QuotaCheck checkQuota(UUID tenantId, long bytes) {
        return http.get().uri("/internal/tenants/{t}/quota/check?bytes={b}", tenantId, bytes)
                .retrieve().body(QuotaCheck.class);
    }

    /** Registers the uploaded file; metadata errors (conflict, quota) are passed through. */
    public Map<String, Object> register(RegisterFile req) {
        try {
            return http.post().uri("/internal/files").body(req).retrieve().body(MAP);
        } catch (HttpClientErrorException e) {
            HttpStatus status = HttpStatus.valueOf(e.getStatusCode().value());
            throw new ApiException(status, "metadata_rejected", e.getResponseBodyAsString());
        }
    }
}
