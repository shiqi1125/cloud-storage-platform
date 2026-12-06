package com.cloudstore.metadata.service;

import com.cloudstore.common.web.ApiException;
import com.cloudstore.metadata.api.Dtos.FileView;
import com.cloudstore.metadata.api.Dtos.PageView;
import com.cloudstore.metadata.config.MetadataProperties;
import com.cloudstore.metadata.domain.FileEntry;
import com.cloudstore.metadata.domain.FileVersion;
import com.cloudstore.metadata.domain.Repositories.FileRepository;
import com.cloudstore.metadata.domain.Repositories.FileVersionRepository;
import com.cloudstore.metadata.domain.Repositories.FolderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class TrashService {

    private static final Logger log = LoggerFactory.getLogger(TrashService.class);

    private final FileRepository files;
    private final FileVersionRepository versions;
    private final FolderRepository folders;
    private final QuotaService quota;
    private final ObjectCleaner cleaner;
    private final MetadataProperties props;

    public TrashService(FileRepository files, FileVersionRepository versions, FolderRepository folders,
                        QuotaService quota, ObjectCleaner cleaner, MetadataProperties props) {
        this.files = files;
        this.versions = versions;
        this.folders = folders;
        this.quota = quota;
        this.cleaner = cleaner;
        this.props = props;
    }

    @Transactional(readOnly = true)
    public PageView<FileView> list(UUID tenantId, int page, int size) {
        Page<FileEntry> p = files.findByTenantIdAndStatusOrderByDeletedAtDesc(tenantId, FileEntry.Status.TRASHED,
                PageRequest.of(page, Math.min(size, 200)));
        return new PageView<>(p.map(FileView::of).getContent(), page, size, p.getTotalElements());
    }

    /** Restores a file; if its folder is gone too, it goes back to the root. */
    @Transactional
    public FileView restore(UUID tenantId, UUID fileId) {
        FileEntry f = requireTrashed(tenantId, fileId);
        if (f.getFolderId() != null
                && folders.findByIdAndTenantIdAndDeletedAtIsNull(f.getFolderId(), tenantId).isEmpty()) {
            f.moveTo(null);
        }
        files.findByTenantIdAndFolderIdAndNameAndStatus(tenantId, f.getFolderId(), f.getName(),
                FileEntry.Status.ACTIVE).ifPresent(clash -> f.setName(restoredName(f.getName())));
        f.restore();
        return FileView.of(f);
    }

    @Transactional
    public void purge(UUID tenantId, UUID fileId) {
        purge(requireTrashed(tenantId, fileId));
    }

    @Transactional
    public int empty(UUID tenantId) {
        List<FileEntry> trashed = files.findByTenantIdAndStatus(tenantId, FileEntry.Status.TRASHED);
        trashed.forEach(this::purge);
        return trashed.size();
    }

    /** Permanently removes files that sat in the trash past the retention period. */
    @Scheduled(cron = "0 23 2 * * *")
    @Transactional
    public void purgeExpired() {
        Instant cutoff = Instant.now().minus(props.trashRetention());
        List<FileEntry> batch;
        int total = 0;
        do {
            batch = files.findByStatusAndDeletedAtBefore(FileEntry.Status.TRASHED, cutoff, PageRequest.of(0, 500));
            batch.forEach(this::purge);
            total += batch.size();
        } while (batch.size() == 500);
        log.info("purged {} expired files from trash", total);
    }

    private void purge(FileEntry f) {
        List<FileVersion> old = versions.findByFileIdOrderByVersionDesc(f.getId());
        long bytes = f.getSize() + old.stream().mapToLong(FileVersion::getSize).sum();
        versions.deleteAll(old);
        files.delete(f);
        files.flush();
        quota.release(f.getTenantId(), bytes, 1);
        cleaner.deleteIfUnreferenced(f.getStorageBackend(), f.getObjectKey());
        old.forEach(v -> cleaner.deleteIfUnreferenced(f.getStorageBackend(), v.getObjectKey()));
    }

    private FileEntry requireTrashed(UUID tenantId, UUID fileId) {
        return files.findByIdAndTenantId(fileId, tenantId)
                .filter(f -> f.getStatus() == FileEntry.Status.TRASHED)
                .orElseThrow(() -> ApiException.notFound("trashed file"));
    }

    private static String restoredName(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) + " (restored)" + name.substring(dot) : name + " (restored)";
    }
}
