package com.cloudstore.metadata.service;

import com.cloudstore.metadata.domain.Repositories.FileRepository;
import com.cloudstore.metadata.domain.Repositories.FileVersionRepository;
import com.cloudstore.metadata.storage.StorageBackendFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Deletes stored objects that no file or version points to any more.
 * Because objects are content-addressed, one object can back many files
 * (copies, deduplicated uploads, old versions), so a reference check is
 * needed. The delete runs after commit so a rollback never loses data.
 */
@Component
public class ObjectCleaner {

    private static final Logger log = LoggerFactory.getLogger(ObjectCleaner.class);

    private final FileRepository files;
    private final FileVersionRepository versions;
    private final StorageBackendFactory backends;

    public ObjectCleaner(FileRepository files, FileVersionRepository versions, StorageBackendFactory backends) {
        this.files = files;
        this.versions = versions;
        this.backends = backends;
    }

    public void deleteIfUnreferenced(String backend, String objectKey) {
        if (files.countByObjectKey(objectKey) > 0 || versions.countByObjectKey(objectKey) > 0) {
            return;
        }
        Runnable delete = () -> {
            try {
                backends.byName(backend).delete(objectKey);
            } catch (RuntimeException e) {
                // left for the orphan sweep; never fail the user's request for it.
                log.warn("could not delete object {}", objectKey, e);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    delete.run();
                }
            });
        } else {
            delete.run();
        }
    }
}
