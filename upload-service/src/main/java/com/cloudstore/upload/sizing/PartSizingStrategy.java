package com.cloudstore.upload.sizing;

/** Chooses the multipart part size for a file. */
public interface PartSizingStrategy {

    /** S3 requires every part except the last to be at least 5 MiB. */
    long S3_MIN_PART = 5L * 1024 * 1024;
    /** S3 allows at most 10,000 parts per upload. */
    int S3_MAX_PARTS = 10_000;

    long partSize(long fileSize);

    default int partCount(long fileSize, long partSize) {
        return fileSize == 0 ? 1 : (int) ((fileSize + partSize - 1) / partSize);
    }
}
