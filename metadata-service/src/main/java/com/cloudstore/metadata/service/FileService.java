package com.cloudstore.metadata.service;

import com.cloudstore.common.events.FileUploadedEvent;
import com.cloudstore.common.storage.StorageKeys;
import com.cloudstore.common.web.ApiException;
import com.cloudstore.metadata.api.Dtos.CopyRequest;
import com.cloudstore.metadata.api.Dtos.FileView;
import com.cloudstore.metadata.api.Dtos.PageView;
import com.cloudstore.metadata.api.Dtos.RegisterFileRequest;
import com.cloudstore.metadata.api.Dtos.UpdateRequest;
import com.cloudstore.metadata.api.Dtos.VersionView;
import com.cloudstore.metadata.config.MetadataProperties;
import com.cloudstore.metadata.domain.FileEntry;
import com.cloudstore.metadata.domain.FileVersion;
import com.cloudstore.metadata.domain.Folder;
import com.cloudstore.metadata.domain.Repositories.FileRepository;
import com.cloudstore.metadata.domain.Repositories.FileVersionRepository;
import com.cloudstore.metadata.events.FileRegistered;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class FileService {

    private final FileRepository files;
    private final FileVersionRepository versions;
    private final FolderService folders;
    private final QuotaService quota;
    private final ObjectCleaner cleaner;
    private final ApplicationEventPublisher events;
    private final MetadataProperties props;

    public FileService(FileRepository files, FileVersionRepository versions, FolderService folders,
                       QuotaService quota, ObjectCleaner cleaner, ApplicationEventPublisher events,
                       MetadataProperties props) {
        this.files = files;
        this.versions = versions;
        this.folders = folders;
        this.quota = quota;
        this.cleaner = cleaner;
        this.events = events;
        this.props = props;
    }

    @Transactional(readOnly = true)
    public FileView get(UUID tenantId, UUID fileId) {
        return FileView.of(requireActive(tenantId, fileId));
    }

    /**
     * Records an uploaded file. If a file with the same name exists in the
     * folder and overwrite is set, the upload becomes its next version;
     * otherwise the name conflicts.
     */
    @Transactional
    public FileView register(RegisterFileRequest req) {
        if (!req.objectKey().equals(StorageKeys.contentKey(req.tenantId(), req.sha256()))) {
            throw ApiException.badRequest("object key does not match content hash");
        }
        Folder folder = req.folderId() == null ? null : folders.require(req.tenantId(), req.folderId());
        Optional<FileEntry> existing = files.findByTenantIdAndFolderIdAndNameAndStatus(
                req.tenantId(), req.folderId(), req.name(), FileEntry.Status.ACTIVE);

        FileEntry file;
        if (existing.isPresent()) {
            if (!req.overwrite()) {
                throw ApiException.conflict("a file with that name already exists");
            }
            file = existing.get();
            quota.charge(req.tenantId(), req.size(), 0);
            versions.save(FileVersion.snapshot(file, req.userId()));
            file.newVersion(req.size(), req.sha256(), req.objectKey(), req.contentType());
            pruneVersions(file);
        } else {
            quota.charge(req.tenantId(), req.size(), 1);
            file = files.save(new FileEntry(UUID.randomUUID(), req.tenantId(), folder, req.name(),
                    req.contentType(), req.size(), req.sha256(), req.objectKey(), req.storageBackend(),
                    req.userId()));
        }
        events.publishEvent(new FileRegistered(new FileUploadedEvent(file.getTenantId(), file.getId(),
                file.getObjectKey(), file.getContentType(), file.getSize(), file.getSha256(), Instant.now())));
        return FileView.of(file);
    }

    /** Existing object for this content, used by uploads to skip sending bytes. */
    @Transactional(readOnly = true)
    public Optional<String> findObjectByHash(UUID tenantId, String sha256) {
        return files.findFirstByTenantIdAndSha256(tenantId, sha256).map(FileEntry::getObjectKey);
    }

    @Transactional
    public FileView update(UUID tenantId, UUID fileId, UpdateRequest req) {
        FileEntry file = requireActive(tenantId, fileId);
        UUID targetFolder = req.moveToRoot() ? null : (req.parentId() != null ? req.parentId() : file.getFolderId());
        String name = req.name() != null ? req.name() : file.getName();
        ensureFree(tenantId, targetFolder, name, fileId);
        if (req.moveToRoot() || req.parentId() != null) {
            file.moveTo(targetFolder == null ? null : folders.require(tenantId, targetFolder));
        }
        file.setName(name);
        return FileView.of(file);
    }

    /** Copies share the stored object; only metadata is duplicated. */
    @Transactional
    public FileView copy(UUID tenantId, UUID userId, UUID fileId, CopyRequest req) {
        FileEntry src = requireActive(tenantId, fileId);
        UUID targetFolder = req.targetFolderId() != null ? req.targetFolderId() : src.getFolderId();
        String name = req.name() != null ? req.name() : copyName(tenantId, targetFolder, src.getName());
        ensureFree(tenantId, targetFolder, name, null);
        quota.charge(tenantId, src.getSize(), 1);
        Folder folder = targetFolder == null ? null : folders.require(tenantId, targetFolder);
        FileEntry copy = files.save(new FileEntry(UUID.randomUUID(), tenantId, folder, name, src.getContentType(),
                src.getSize(), src.getSha256(), src.getObjectKey(), src.getStorageBackend(), userId));
        return FileView.of(copy);
    }

    @Transactional
    public void trash(UUID tenantId, UUID fileId) {
        requireActive(tenantId, fileId).trash();
    }

    @Transactional(readOnly = true)
    public List<VersionView> versions(UUID tenantId, UUID fileId) {
        FileEntry file = requireActive(tenantId, fileId);
        List<VersionView> out = new ArrayList<>();
        out.add(new VersionView(file.getVersion(), file.getSize(), file.getSha256(), file.getCreatedBy(),
                file.getUpdatedAt(), true));
        versions.findByFileIdOrderByVersionDesc(fileId).forEach(v -> out.add(VersionView.of(v)));
        return out;
    }

    /** Makes an old version current again by recording it as a new version. */
    @Transactional
    public FileView restoreVersion(UUID tenantId, UUID userId, UUID fileId, int version) {
        FileEntry file = requireActive(tenantId, fileId);
        FileVersion old = versions.findByFileIdAndVersion(fileId, version)
                .orElseThrow(() -> ApiException.notFound("version"));
        quota.charge(tenantId, old.getSize(), 0);
        versions.save(FileVersion.snapshot(file, userId));
        file.newVersion(old.getSize(), old.getSha256(), old.getObjectKey(), file.getContentType());
        pruneVersions(file);
        return FileView.of(file);
    }

    @Transactional(readOnly = true)
    public PageView<FileView> recent(UUID tenantId, int page, int size) {
        Page<FileEntry> p = files.findByTenantIdAndStatusOrderByUpdatedAtDesc(tenantId, FileEntry.Status.ACTIVE,
                PageRequest.of(page, Math.min(size, 200)));
        return new PageView<>(p.map(FileView::of).getContent(), page, size, p.getTotalElements());
    }

    private void pruneVersions(FileEntry file) {
        List<FileVersion> all = versions.findByFileIdOrderByVersionDesc(file.getId());
        for (int i = props.maxVersions(); i < all.size(); i++) {
            FileVersion v = all.get(i);
            versions.delete(v);
            quota.release(file.getTenantId(), v.getSize(), 0);
            cleaner.deleteIfUnreferenced(file.getStorageBackend(), v.getObjectKey());
        }
    }

    private void ensureFree(UUID tenantId, UUID folderId, String name, UUID self) {
        files.findByTenantIdAndFolderIdAndNameAndStatus(tenantId, folderId, name, FileEntry.Status.ACTIVE)
                .filter(f -> !f.getId().equals(self))
                .ifPresent(f -> {
                    throw ApiException.conflict("a file with that name already exists");
                });
    }

    private String copyName(UUID tenantId, UUID folderId, String name) {
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        for (int i = 1; i < 1000; i++) {
            String candidate = base + " (copy" + (i == 1 ? "" : " " + i) + ")" + ext;
            if (files.findByTenantIdAndFolderIdAndNameAndStatus(tenantId, folderId, candidate,
                    FileEntry.Status.ACTIVE).isEmpty()) {
                return candidate;
            }
        }
        throw ApiException.conflict("too many copies");
    }

    FileEntry requireActive(UUID tenantId, UUID fileId) {
        return files.findByIdAndTenantId(fileId, tenantId)
                .filter(f -> f.getStatus() == FileEntry.Status.ACTIVE)
                .orElseThrow(() -> ApiException.notFound("file"));
    }
}
