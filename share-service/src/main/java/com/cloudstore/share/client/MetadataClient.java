package com.cloudstore.share.client;

import com.cloudstore.common.web.ApiException;
import com.cloudstore.share.config.ShareProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.UUID;

@Component
public class MetadataClient {

    private final RestClient http;

    public MetadataClient(ShareProperties props) {
        this.http = RestClient.builder().baseUrl(props.metadataUrl()).build();
    }

    public record FileInfo(UUID id, String name, String contentType, long size, String sha256, String status) {
    }

    public FileInfo file(UUID tenantId, UUID fileId) {
        try {
            return http.get().uri("/internal/tenants/{t}/files/{f}", tenantId, fileId)
                    .retrieve().body(FileInfo.class);
        } catch (HttpClientErrorException.NotFound e) {
            throw ApiException.notFound("file");
        }
    }
}
