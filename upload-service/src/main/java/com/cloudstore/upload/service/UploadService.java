package com.cloudstore.upload.service;

import com.cloudstore.common.storage.StorageKeys;
import com.cloudstore.common.tenant.TenantContext;
import com.cloudstore.common.web.ApiException;
import com.cloudstore.upload.api.Dtos.ConfirmPartRequest;
import com.cloudstore.upload.api.Dtos.InitRequest;
import com.cloudstore.upload.api.Dtos.InitResponse;
import com.cloudstore.upload.api.Dtos.PartUrl;
import com.cloudstore.upload.api.Dtos.StatusView;
import com.cloudstore.upload.client.MetadataClient;
import com.cloudstore.upload.client.MetadataClient.RegisterFile;
import com.cloudstore.upload.config.UploadProperties;
import com.cloudstore.upload.domain.PartInfo;
import com.cloudstore.upload.domain.UploadSession;
import com.cloudstore.upload.domain.UploadState;
import com.cloudstore.upload.sizing.PartSizingStrategy;
import com.cloudstore.upload.store.UploadSessionStore;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.ChecksumAlgorithm;
import software.amazon.awssdk.services.s3.model.CompletedPart;
import software.amazon.awssdk.services.s3.model.NoSuchUploadException;
import software.amazon.awssdk.services.s3.model.Part;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedUploadPartRequest;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Resumable large-file uploads.
 *
 * <ol>
 *   <li>init: the client sends name, size and SHA-256. If the tenant already
 *       stores those bytes the file is registered immediately (dedup). If the
 *       same content is already being uploaded, that session is resumed.
 *       Otherwise an S3 multipart upload is created.</li>
 *   <li>The client asks for presigned URLs and PUTs parts straight to S3,
 *       in parallel and in any order. Each part carries its SHA-256, which S3
 *       verifies.</li>
 *   <li>status: S3's own list of parts is the source of truth, so after a
 *       crash or network drop the client only re-sends the missing parts.</li>
 *   <li>complete: under a distributed lock, the parts are checked, the upload
 *       is completed, the object size is verified and the file is
 *       registered with metadata-service.</li>
 * </ol>
 */
@Service
public class UploadService {

    private static final Logger log = LoggerFactory.getLogger(UploadService.class);

    private final S3Client s3;
    private final S3Presigner presigner;
    private final UploadSessionStore store;
    private final MetadataClient metadata;
    private final RedissonClient redisson;
    private final PartSizingStrategy sizing;
    private final UploadProperties props;

    public UploadService(S3Client s3, S3Presigner presigner, UploadSessionStore store, MetadataClient metadata,
                         RedissonClient redisson, PartSizingStrategy sizing, UploadProperties props) {
        this.s3 = s3;
        this.presigner = presigner;
        this.store = store;
        this.metadata = metadata;
        this.redisson = redisson;
        this.sizing = sizing;
        this.props = props;
    }

    public InitResponse init(InitRequest req) {
        UUID tenantId = TenantContext.tenantId();
        UUID userId = TenantContext.userId();
        String sha = req.sha256().toLowerCase();
        String contentType = req.contentType() == null || req.contentType().isBlank()
                ? "application/octet-stream" : req.contentType();

        if (req.size() > props.maxFileSize().toBytes()) {
            throw ApiException.badRequest("file exceeds the maximum size of " + props.maxFileSize());
        }
        if (!metadata.checkQuota(tenantId, req.size()).allowed()) {
            throw ApiException.quotaExceeded("not enough storage left for this file");
        }

        // Dedup is scoped to the tenant, so a hash can only claim bytes the
        // caller's own organization already holds.
        Optional<String> existing = metadata.existingObject(tenantId, sha);
        if (existing.isPresent()) {
            Map<String, Object> file = metadata.register(new RegisterFile(tenantId, userId, req.folderId(),
                    req.fileName(), contentType, req.size(), sha, existing.get(), "STANDARD", req.overwrite()));
            return new InitResponse(null, UploadState.COMPLETED, true, false, 0, 0, List.of(), null, file);
        }

        RLock lock = redisson.getLock("lock:upload-init:" + tenantId + ":" + sha);
        lock.lock(props.lockLease().toMillis(), TimeUnit.MILLISECONDS);
        try {
            Optional<UploadSession> open = store.findOpenByHash(tenantId, sha).flatMap(store::find)
                    .filter(s -> s.state() == UploadState.IN_PROGRESS);
            if (open.isPresent()) {
                UploadSession s = open.get();
                if (!s.userId().equals(userId)) {
                    throw ApiException.conflict("this content is being uploaded by another user");
                }
                return new InitResponse(s.uploadId(), s.state(), false, true, s.partSize(), s.partCount(),
                        completedParts(s), s.expiresAt(), null);
            }

            long partSize = sizing.partSize(req.size());
            int partCount = sizing.partCount(req.size(), partSize);
            String key = StorageKeys.contentKey(tenantId, sha);
            String s3UploadId = s3.createMultipartUpload(b -> b.bucket(props.bucket()).key(key)
                    .contentType(contentType).checksumAlgorithm(ChecksumAlgorithm.SHA256)).uploadId();

            Instant now = Instant.now();
            UploadSession s = new UploadSession(UUID.randomUUID(), tenantId, userId, req.folderId(), req.fileName(),
                    contentType, req.size(), sha, req.overwrite(), key, s3UploadId, partSize, partCount,
                    UploadState.IN_PROGRESS, now, now.plus(props.sessionTtl()));
            store.create(s);
            log.info("upload started id={} size={} parts={}x{}", s.uploadId(), req.size(), partCount, partSize);
            return new InitResponse(s.uploadId(), s.state(), false, false, partSize, partCount, List.of(),
                    s.expiresAt(), null);
        } finally {
            lock.unlock();
        }
    }

    public StatusView status(UUID uploadId) {
        UploadSession s = requireOwn(uploadId);
        Map<Integer, Part> parts = s.state() == UploadState.IN_PROGRESS ? s3Parts(s) : Map.of();
        List<Integer> done = new ArrayList<>(parts.keySet());
        List<Integer> missing = new ArrayList<>();
        long bytes = 0;
        for (int n = 1; n <= s.partCount(); n++) {
            Part p = parts.get(n);
            if (p == null) {
                missing.add(n);
            } else {
                bytes += p.size();
            }
        }
        return new StatusView(uploadId, s.fileName(), s.size(), s.state(), s.partSize(), s.partCount(), done,
                missing, bytes, s.expiresAt());
    }

    public List<PartUrl> partUrls(UUID uploadId, List<Integer> partNumbers) {
        UploadSession s = requireInProgress(uploadId);
        Instant expires = Instant.now().plus(props.presignTtl());
        List<PartUrl> urls = new ArrayList<>();
        for (int n : partNumbers) {
            long size = expectedSize(s, n);
            PresignedUploadPartRequest p = presigner.presignUploadPart(r -> r
                    .signatureDuration(props.presignTtl())
                    .uploadPartRequest(u -> u.bucket(props.bucket()).key(s.objectKey()).uploadId(s.s3UploadId())
                            .partNumber(n).contentLength(size).checksumAlgorithm(ChecksumAlgorithm.SHA256)));
            urls.add(new PartUrl(n, p.url().toString(), size, p.signedHeaders(), expires));
        }
        return urls;
    }

    /** Optional client receipt for a part; lets status work without asking S3. */
    public void confirmPart(UUID uploadId, int partNumber, ConfirmPartRequest req) {
        UploadSession s = requireInProgress(uploadId);
        if (req.size() != expectedSize(s, partNumber)) {
            throw ApiException.badRequest("part " + partNumber + " should be " + expectedSize(s, partNumber)
                    + " bytes");
        }
        store.putPart(s, new PartInfo(partNumber, req.etag(), req.checksumSha256(), req.size()));
    }

    public Map<String, Object> complete(UUID uploadId) {
        UploadSession owned = requireOwn(uploadId);
        RLock lock = redisson.getLock("lock:upload-complete:" + uploadId);
        boolean locked;
        try {
            locked = lock.tryLock(0, props.lockLease().toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw ApiException.conflict("interrupted");
        }
        if (!locked) {
            throw ApiException.conflict("completion already in progress");
        }
        try {
            // a retried request after success gets the same answer.
            Optional<Map<String, Object>> done = store.result(uploadId);
            if (done.isPresent()) {
                return done.get();
            }
            UploadSession s = store.find(uploadId).orElse(owned);
            if (s.state() != UploadState.IN_PROGRESS && s.state() != UploadState.COMPLETING) {
                throw ApiException.conflict("upload is " + s.state());
            }

            Map<Integer, Part> parts = s3Parts(s);
            Map<Integer, PartInfo> receipts = store.parts(uploadId);
            List<CompletedPart> completed = new ArrayList<>();
            for (int n = 1; n <= s.partCount(); n++) {
                Part p = parts.get(n);
                if (p == null) {
                    throw ApiException.badRequest("part " + n + " has not been uploaded");
                }
                if (p.size() != expectedSize(s, n)) {
                    throw ApiException.badRequest("part " + n + " has the wrong size");
                }
                PartInfo receipt = receipts.get(n);
                if (receipt != null && !receipt.checksumSha256().equals(p.checksumSHA256())) {
                    throw ApiException.badRequest("part " + n + " checksum does not match what was sent");
                }
                completed.add(CompletedPart.builder().partNumber(n).eTag(p.eTag())
                        .checksumSHA256(p.checksumSHA256()).build());
            }

            store.update(s.withState(UploadState.COMPLETING));
            s3.completeMultipartUpload(b -> b.bucket(props.bucket()).key(s.objectKey()).uploadId(s.s3UploadId())
                    .multipartUpload(m -> m.parts(completed)));
            long stored = s3.headObject(b -> b.bucket(props.bucket()).key(s.objectKey())).contentLength();
            if (stored != s.size()) {
                throw ApiException.badRequest("stored object is " + stored + " bytes, expected " + s.size());
            }

            Map<String, Object> file;
            try {
                file = metadata.register(new RegisterFile(s.tenantId(), s.userId(), s.folderId(), s.fileName(),
                        s.contentType(), s.size(), s.sha256(), s.objectKey(), "STANDARD", s.overwrite()));
            } catch (ApiException e) {
                // e.g. name taken or quota used up meanwhile; drop the bytes if nothing else uses them.
                if (metadata.existingObject(s.tenantId(), s.sha256()).isEmpty()) {
                    s3.deleteObject(b -> b.bucket(props.bucket()).key(s.objectKey()));
                }
                store.update(s.withState(UploadState.ABORTED));
                store.close(s);
                throw e;
            }
            store.saveResult(s, file);
            store.update(s.withState(UploadState.COMPLETED));
            store.close(s);
            log.info("upload completed id={} file={}", uploadId, file.get("id"));
            return file;
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    public void abort(UUID uploadId) {
        UploadSession s = requireOwn(uploadId);
        if (s.state() == UploadState.COMPLETED) {
            throw ApiException.conflict("upload already completed");
        }
        try {
            s3.abortMultipartUpload(b -> b.bucket(props.bucket()).key(s.objectKey()).uploadId(s.s3UploadId()));
        } catch (NoSuchUploadException e) {
            // already gone; nothing to clean up in S3.
        }
        store.update(s.withState(UploadState.ABORTED));
        store.close(s);
    }

    public List<StatusView> openUploads() {
        UUID userId = TenantContext.userId();
        List<StatusView> out = new ArrayList<>();
        for (String id : store.openUploadIds(userId)) {
            store.find(UUID.fromString(id))
                    .filter(s -> s.state() == UploadState.IN_PROGRESS)
                    .ifPresent(s -> out.add(status(s.uploadId())));
        }
        return out;
    }

    private Map<Integer, Part> s3Parts(UploadSession s) {
        Map<Integer, Part> parts = new TreeMap<>();
        try {
            s3.listPartsPaginator(b -> b.bucket(props.bucket()).key(s.objectKey()).uploadId(s.s3UploadId()))
                    .parts().forEach(p -> parts.put(p.partNumber(), p));
        } catch (NoSuchUploadException e) {
            throw ApiException.conflict("the storage upload expired; start again");
        }
        return parts;
    }

    private List<Integer> completedParts(UploadSession s) {
        return new ArrayList<>(s3Parts(s).keySet());
    }

    private long expectedSize(UploadSession s, int partNumber) {
        try {
            return s.expectedPartSize(partNumber);
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest(e.getMessage());
        }
    }

    private UploadSession requireOwn(UUID uploadId) {
        UploadSession s = store.find(uploadId).orElseThrow(() -> ApiException.notFound("upload"));
        if (!s.tenantId().equals(TenantContext.tenantId()) || !s.userId().equals(TenantContext.userId())) {
            throw ApiException.notFound("upload");
        }
        return s;
    }

    private UploadSession requireInProgress(UUID uploadId) {
        UploadSession s = requireOwn(uploadId);
        if (s.state() != UploadState.IN_PROGRESS) {
            throw ApiException.conflict("upload is " + s.state());
        }
        return s;
    }
}
