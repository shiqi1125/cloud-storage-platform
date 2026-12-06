package com.cloudstore.metadata.service;

import com.cloudstore.common.web.ApiException;
import com.cloudstore.metadata.api.Dtos.FileView;
import com.cloudstore.metadata.api.Dtos.FolderListing;
import com.cloudstore.metadata.api.Dtos.FolderView;
import com.cloudstore.metadata.api.Dtos.UpdateRequest;
import com.cloudstore.metadata.domain.FileEntry;
import com.cloudstore.metadata.domain.Folder;
import com.cloudstore.metadata.domain.Repositories.FileRepository;
import com.cloudstore.metadata.domain.Repositories.FolderRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class FolderService {

    private final FolderRepository folders;
    private final FileRepository files;

    public FolderService(FolderRepository folders, FileRepository files) {
        this.folders = folders;
        this.files = files;
    }

    @Transactional
    public FolderView create(UUID tenantId, UUID userId, String name, UUID parentId) {
        Folder parent = parentId == null ? null : require(tenantId, parentId);
        if (folders.existsByTenantIdAndParentIdAndNameAndDeletedAtIsNull(tenantId, parentId, name)) {
            throw ApiException.conflict("a folder with that name already exists");
        }
        return FolderView.of(folders.save(new Folder(tenantId, parent, name, userId)));
    }

    /** Folder contents: subfolders, then a page of files sorted by the given field. */
    @Transactional(readOnly = true)
    public FolderListing list(UUID tenantId, UUID folderId, int page, int size, String sort) {
        Folder folder = folderId == null ? null : require(tenantId, folderId);
        List<FolderView> sub = folders.findByTenantIdAndParentIdAndDeletedAtIsNullOrderByName(tenantId, folderId)
                .stream().map(FolderView::of).toList();
        Sort order = switch (sort == null ? "name" : sort) {
            case "size" -> Sort.by(Sort.Direction.DESC, "size");
            case "updated" -> Sort.by(Sort.Direction.DESC, "updatedAt");
            default -> Sort.by("name");
        };
        Page<FileEntry> p = files.findByTenantIdAndFolderIdAndStatus(tenantId, folderId, FileEntry.Status.ACTIVE,
                PageRequest.of(page, Math.min(size, 500), order));
        return new FolderListing(folder == null ? null : FolderView.of(folder), sub,
                p.map(FileView::of).getContent(), page, size, p.getTotalElements());
    }

    /**
     * Renames and/or moves a folder. Descendant paths and the denormalized
     * folder_path of every file below are rewritten in the same transaction;
     * the CDC stream then carries the new paths to the search index.
     */
    @Transactional
    public FolderView update(UUID tenantId, UUID folderId, UpdateRequest req) {
        Folder folder = require(tenantId, folderId);
        String oldPath = folder.getPath();

        UUID newParentId = req.moveToRoot() ? null : (req.parentId() != null ? req.parentId() : folder.getParentId());
        Folder newParent = newParentId == null ? null : require(tenantId, newParentId);
        if (newParent != null && (newParent.getId().equals(folderId)
                || newParent.getPath().startsWith(oldPath + "/"))) {
            throw ApiException.badRequest("cannot move a folder into itself");
        }
        String newName = req.name() != null ? req.name() : folder.getName();
        boolean nameOrParentChanged = !newName.equals(folder.getName())
                || (newParentId == null ? folder.getParentId() != null : !newParentId.equals(folder.getParentId()));
        if (nameOrParentChanged
                && folders.existsByTenantIdAndParentIdAndNameAndDeletedAtIsNull(tenantId, newParentId, newName)) {
            throw ApiException.conflict("a folder with that name already exists");
        }

        folder.setName(newName);
        folder.setParentId(newParentId);
        folder.setPath(Folder.childPath(newParent == null ? "" : newParent.getPath(), newName));
        String newPath = folder.getPath();
        if (!newPath.equals(oldPath)) {
            for (Folder d : folders.findDescendants(tenantId, oldPath)) {
                d.setPath(newPath + d.getPath().substring(oldPath.length()));
            }
            for (FileEntry f : files.findActiveUnderPath(tenantId, oldPath)) {
                f.setFolderPath(newPath + f.getFolderPath().substring(oldPath.length()));
                f.touch();
            }
        }
        return FolderView.of(folder);
    }

    /** Moves the folder and everything below it to the trash. */
    @Transactional
    public int trash(UUID tenantId, UUID folderId) {
        Folder folder = require(tenantId, folderId);
        Instant now = Instant.now();
        List<Folder> all = new ArrayList<>(folders.findDescendants(tenantId, folder.getPath()));
        all.add(folder);
        all.forEach(f -> f.setDeletedAt(now));
        List<FileEntry> inside = files.findActiveUnderPath(tenantId, folder.getPath());
        inside.forEach(FileEntry::trash);
        return inside.size();
    }

    @Transactional(readOnly = true)
    public List<FolderView> breadcrumbs(UUID tenantId, UUID folderId) {
        List<FolderView> chain = new ArrayList<>();
        UUID cur = folderId;
        while (cur != null) {
            Folder f = require(tenantId, cur);
            chain.add(0, FolderView.of(f));
            cur = f.getParentId();
        }
        return chain;
    }

    Folder require(UUID tenantId, UUID folderId) {
        return folders.findByIdAndTenantIdAndDeletedAtIsNull(folderId, tenantId)
                .orElseThrow(() -> ApiException.notFound("folder"));
    }
}
