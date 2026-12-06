package com.cloudstore.share.service;

import com.cloudstore.common.web.ApiException;
import com.cloudstore.share.api.Dtos.CreateShareRequest;
import com.cloudstore.share.api.Dtos.CreatedShare;
import com.cloudstore.share.api.Dtos.DownloadUrl;
import com.cloudstore.share.api.Dtos.PublicShareView;
import com.cloudstore.share.api.Dtos.ShareView;
import com.cloudstore.share.api.Dtos.UpdateShareRequest;
import com.cloudstore.share.client.MetadataClient;
import com.cloudstore.share.client.MetadataClient.FileInfo;
import com.cloudstore.share.config.ShareProperties;
import com.cloudstore.share.domain.ShareLink;
import com.cloudstore.share.domain.ShareLinkRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class ShareService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final ShareLinkRepository links;
    private final MetadataClient metadata;
    private final DownloadUrls downloads;
    private final PasswordEncoder encoder;
    private final StringRedisTemplate redis;
    private final ShareProperties props;

    public ShareService(ShareLinkRepository links, MetadataClient metadata, DownloadUrls downloads,
                        PasswordEncoder encoder, StringRedisTemplate redis, ShareProperties props) {
        this.links = links;
        this.metadata = metadata;
        this.downloads = downloads;
        this.encoder = encoder;
        this.redis = redis;
        this.props = props;
    }

    /** Direct download for a signed-in member of the tenant. */
    public DownloadUrl download(UUID tenantId, UUID fileId) {
        return downloads.forFile(tenantId, activeFile(tenantId, fileId));
    }

    @Transactional
    public CreatedShare create(UUID tenantId, UUID userId, CreateShareRequest req) {
        activeFile(tenantId, req.fileId());
        Instant expires = req.expiresInHours() == null
                ? Instant.now().plus(props.maxLinkLifetime())
                : Instant.now().plus(Duration.ofHours(req.expiresInHours()));
        String token = newToken();
        ShareLink link = links.save(new ShareLink(tenantId, req.fileId(), sha256(token),
                req.permission() == null ? ShareLink.Permission.DOWNLOAD : req.permission(),
                req.password() == null ? null : encoder.encode(req.password()),
                expires, req.maxDownloads(), userId));
        return new CreatedShare(link.getId(), props.publicBaseUrl() + token, token, expires);
    }

    @Transactional(readOnly = true)
    public List<ShareView> list(UUID tenantId, UUID fileId) {
        Instant now = Instant.now();
        List<ShareLink> found = fileId == null
                ? links.findByTenantIdAndRevokedAtIsNullOrderByCreatedAtDesc(tenantId)
                : links.findByTenantIdAndFileIdOrderByCreatedAtDesc(tenantId, fileId);
        return found.stream().map(s -> ShareView.of(s, now)).toList();
    }

    @Transactional
    public ShareView update(UUID tenantId, UUID shareId, UpdateShareRequest req) {
        ShareLink s = links.findByIdAndTenantId(shareId, tenantId).orElseThrow(() -> ApiException.notFound("share"));
        if (req.expiresInHours() != null) {
            s.setExpiresAt(Instant.now().plus(Duration.ofHours(req.expiresInHours())));
        }
        if (req.maxDownloads() != null) {
            s.setMaxDownloads(req.maxDownloads());
        }
        return ShareView.of(s, Instant.now());
    }

    @Transactional
    public void revoke(UUID tenantId, UUID shareId) {
        links.findByIdAndTenantId(shareId, tenantId).orElseThrow(() -> ApiException.notFound("share")).revoke();
    }

    /** What an anonymous visitor of a link sees before downloading. */
    @Transactional(readOnly = true)
    public PublicShareView resolve(String token) {
        ShareLink s = usable(token);
        FileInfo f = activeFile(s.getTenantId(), s.getFileId());
        return new PublicShareView(f.name(), f.size(), f.contentType(), s.getPasswordHash() != null,
                s.getPermission() == ShareLink.Permission.DOWNLOAD, s.getExpiresAt());
    }

    @Transactional
    public DownloadUrl publicDownload(String token, String password) {
        ShareLink s = usable(token);
        if (s.getPermission() != ShareLink.Permission.DOWNLOAD) {
            throw ApiException.forbidden("this link does not allow downloads");
        }
        if (s.getPasswordHash() != null) {
            checkPassword(s, password);
        }
        if (links.claimDownload(s.getId(), Instant.now()) == 0) {
            throw new ApiException(HttpStatus.GONE, "link_exhausted", "this link has expired or reached its limit");
        }
        return downloads.forFile(s.getTenantId(), activeFile(s.getTenantId(), s.getFileId()));
    }

    /** Wrong passwords are counted per link so a link cannot be brute-forced. */
    private void checkPassword(ShareLink s, String password) {
        String key = "share-pw-fail:" + s.getId();
        String fails = redis.opsForValue().get(key);
        if (fails != null && Integer.parseInt(fails) >= props.maxPasswordAttempts()) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "locked", "too many wrong passwords");
        }
        if (password == null || !encoder.matches(password, s.getPasswordHash())) {
            Long n = redis.opsForValue().increment(key);
            if (n != null && n == 1) {
                redis.expire(key, Duration.ofHours(1));
            }
            throw ApiException.forbidden("wrong password");
        }
    }

    private ShareLink usable(String token) {
        ShareLink s = links.findByTokenHash(sha256(token)).orElseThrow(() -> ApiException.notFound("share"));
        if (!s.isUsable(Instant.now())) {
            throw new ApiException(HttpStatus.GONE, "link_expired", "this link is no longer available");
        }
        return s;
    }

    private FileInfo activeFile(UUID tenantId, UUID fileId) {
        FileInfo f = metadata.file(tenantId, fileId);
        if (!"ACTIVE".equals(f.status())) {
            throw ApiException.notFound("file");
        }
        return f;
    }

    private static String newToken() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
