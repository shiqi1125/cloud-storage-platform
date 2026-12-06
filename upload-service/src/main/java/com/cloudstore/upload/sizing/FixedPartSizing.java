package com.cloudstore.upload.sizing;

/** Same part size for every file, grown only when the part limit would be hit. */
public class FixedPartSizing implements PartSizingStrategy {

    private final long partSize;
    private final int maxParts;

    public FixedPartSizing(long partSize, int maxParts) {
        this.partSize = Math.max(partSize, S3_MIN_PART);
        this.maxParts = Math.min(maxParts, S3_MAX_PARTS);
    }

    @Override
    public long partSize(long fileSize) {
        long needed = (fileSize + maxParts - 1) / maxParts;
        return Math.max(partSize, needed);
    }
}
