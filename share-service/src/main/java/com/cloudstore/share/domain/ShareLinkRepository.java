package com.cloudstore.share.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShareLinkRepository extends JpaRepository<ShareLink, UUID> {

    Optional<ShareLink> findByTokenHash(String tokenHash);

    Optional<ShareLink> findByIdAndTenantId(UUID id, UUID tenantId);

    List<ShareLink> findByTenantIdAndFileIdOrderByCreatedAtDesc(UUID tenantId, UUID fileId);

    List<ShareLink> findByTenantIdAndRevokedAtIsNullOrderByCreatedAtDesc(UUID tenantId);

    /**
     * Counts a download only if the link is still usable. Doing the check
     * in the UPDATE makes the download limit hold under concurrent requests.
     */
    @Modifying
    @Query("update ShareLink s set s.downloadCount = s.downloadCount + 1 where s.id = :id "
            + "and s.revokedAt is null and (s.expiresAt is null or s.expiresAt > :now) "
            + "and (s.maxDownloads is null or s.downloadCount < s.maxDownloads)")
    int claimDownload(UUID id, Instant now);
}
