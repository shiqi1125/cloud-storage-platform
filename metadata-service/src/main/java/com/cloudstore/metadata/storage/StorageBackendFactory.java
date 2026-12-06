package com.cloudstore.metadata.storage;

import com.cloudstore.metadata.config.MetadataProperties;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Picks the storage backend for a file: by the name recorded on the file
 * for existing data, or by the tenant's storage class for new uploads.
 */
@Component
public class StorageBackendFactory {

    private final Map<String, StorageBackend> backends;
    private final String defaultBackend;

    public StorageBackendFactory(List<StorageBackend> backends, MetadataProperties props) {
        this.backends = backends.stream().collect(Collectors.toMap(StorageBackend::name, Function.identity()));
        this.defaultBackend = props.defaultBackend();
        if (!this.backends.containsKey(defaultBackend)) {
            throw new IllegalStateException("default backend " + defaultBackend + " is not configured");
        }
    }

    public StorageBackend byName(String name) {
        StorageBackend b = backends.get(name);
        if (b == null) {
            throw new IllegalArgumentException("unknown storage backend " + name);
        }
        return b;
    }

    public StorageBackend forStorageClass(String storageClass) {
        return backends.getOrDefault(storageClass, backends.get(defaultBackend));
    }
}
