package com.cloudstore.share.service;

import com.cloudstore.common.storage.StorageKeys;
import com.cloudstore.share.api.Dtos.DownloadUrl;
import com.cloudstore.share.client.MetadataClient.FileInfo;
import com.cloudstore.share.config.ShareProperties;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

/**
 * Presigned S3 GET URLs. Bytes never pass through the services: clients
 * download straight from S3, and the response headers make the browser save
 * the file under its real name.
 */
@Component
public class DownloadUrls {

    private final S3Presigner presigner;
    private final ShareProperties props;

    public DownloadUrls(S3Presigner presigner, ShareProperties props) {
        this.presigner = presigner;
        this.props = props;
    }

    public DownloadUrl forFile(UUID tenantId, FileInfo file) {
        String key = StorageKeys.contentKey(tenantId, file.sha256());
        String encoded = URLEncoder.encode(file.name(), StandardCharsets.UTF_8).replace("+", "%20");
        var req = presigner.presignGetObject(r -> r
                .signatureDuration(props.downloadUrlTtl())
                .getObjectRequest(g -> g.bucket(props.bucket()).key(key)
                        .responseContentType(file.contentType())
                        .responseContentDisposition("attachment; filename*=UTF-8''" + encoded)));
        return new DownloadUrl(req.url().toString(), Instant.now().plus(props.downloadUrlTtl()));
    }
}
