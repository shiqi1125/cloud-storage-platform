package com.cloudstore.metadata.storage;

/**
 * Where file bytes live. Implementations differ in storage class and
 * location; callers pick one through {@link StorageBackendFactory}.
 */
public interface StorageBackend {

    /** Name stored on each file row so the right backend is used later. */
    String name();

    boolean exists(String key);

    void copy(String sourceKey, String targetKey);

    void delete(String key);
}
