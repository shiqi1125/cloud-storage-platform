package com.cloudstore.metadata.storage;

import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.StorageClass;

/** S3 bucket with a fixed storage class (STANDARD, STANDARD_IA, ...). */
public class S3StorageBackend implements StorageBackend {

    private final String name;
    private final S3Client s3;
    private final String bucket;
    private final StorageClass storageClass;

    public S3StorageBackend(String name, S3Client s3, String bucket, StorageClass storageClass) {
        this.name = name;
        this.s3 = s3;
        this.bucket = bucket;
        this.storageClass = storageClass;
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public boolean exists(String key) {
        try {
            s3.headObject(b -> b.bucket(bucket).key(key));
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        }
    }

    @Override
    public void copy(String sourceKey, String targetKey) {
        s3.copyObject(b -> b.sourceBucket(bucket).sourceKey(sourceKey)
                .destinationBucket(bucket).destinationKey(targetKey)
                .storageClass(storageClass));
    }

    @Override
    public void delete(String key) {
        s3.deleteObject(b -> b.bucket(bucket).key(key));
    }
}
