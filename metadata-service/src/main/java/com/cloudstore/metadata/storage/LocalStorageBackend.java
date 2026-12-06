package com.cloudstore.metadata.storage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Filesystem backend for local development and tests. */
public class LocalStorageBackend implements StorageBackend {

    private final Path root;

    public LocalStorageBackend(Path root) {
        this.root = root;
    }

    @Override
    public String name() {
        return "LOCAL";
    }

    @Override
    public boolean exists(String key) {
        return Files.exists(resolve(key));
    }

    @Override
    public void copy(String sourceKey, String targetKey) {
        try {
            Path target = resolve(targetKey);
            Files.createDirectories(target.getParent());
            Files.copy(resolve(sourceKey), target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Path resolve(String key) {
        Path p = root.resolve(key).normalize();
        if (!p.startsWith(root)) {
            throw new IllegalArgumentException("key escapes storage root: " + key);
        }
        return p;
    }
}
