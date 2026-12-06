package com.cloudstore.metadata.domain;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class Repositories {

    private Repositories() {
    }

    public interface FolderRepository extends JpaRepository<Folder, UUID> {
        Optional<Folder> findByIdAndTenantIdAndDeletedAtIsNull(UUID id, UUID tenantId);

        List<Folder> findByTenantIdAndParentIdAndDeletedAtIsNullOrderByName(UUID tenantId, UUID parentId);

        boolean existsByTenantIdAndParentIdAndNameAndDeletedAtIsNull(UUID tenantId, UUID parentId, String name);

        @Query("select f from Folder f where f.tenantId = :tenantId and f.path like concat(:prefix, '/%')")
        List<Folder> findDescendants(UUID tenantId, String prefix);
    }

    public interface FileRepository extends JpaRepository<FileEntry, UUID> {
        Optional<FileEntry> findByIdAndTenantId(UUID id, UUID tenantId);

        Optional<FileEntry> findByTenantIdAndFolderIdAndNameAndStatus(UUID tenantId, UUID folderId, String name,
                                                                     FileEntry.Status status);

        Page<FileEntry> findByTenantIdAndFolderIdAndStatus(UUID tenantId, UUID folderId, FileEntry.Status status,
                                                           Pageable page);

        Page<FileEntry> findByTenantIdAndStatusOrderByUpdatedAtDesc(UUID tenantId, FileEntry.Status status,
                                                                    Pageable page);

        Page<FileEntry> findByTenantIdAndStatusOrderByDeletedAtDesc(UUID tenantId, FileEntry.Status status,
                                                                    Pageable page);

        Optional<FileEntry> findFirstByTenantIdAndSha256(UUID tenantId, String sha256);

        long countByObjectKey(String objectKey);

        @Query("select f from FileEntry f where f.tenantId = :tenantId and f.status = 'ACTIVE' "
                + "and (f.folderPath = :path or f.folderPath like concat(:path, '/%'))")
        List<FileEntry> findActiveUnderPath(UUID tenantId, String path);

        List<FileEntry> findByStatusAndDeletedAtBefore(FileEntry.Status status, Instant cutoff, Pageable page);

        List<FileEntry> findByTenantIdAndStatus(UUID tenantId, FileEntry.Status status);
    }

    public interface FileVersionRepository extends JpaRepository<FileVersion, UUID> {
        List<FileVersion> findByFileIdOrderByVersionDesc(UUID fileId);

        Optional<FileVersion> findByFileIdAndVersion(UUID fileId, int version);

        long countByObjectKey(String objectKey);
    }

    public interface TenantUsageRepository extends JpaRepository<TenantUsage, UUID> {
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select u from TenantUsage u where u.tenantId = :tenantId")
        Optional<TenantUsage> lockByTenantId(UUID tenantId);

        @Modifying
        @Query("update TenantUsage u set u.usedBytes = u.usedBytes + :bytes, u.fileCount = u.fileCount + :files "
                + "where u.tenantId = :tenantId")
        int add(UUID tenantId, long bytes, long files);
    }
}
