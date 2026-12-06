package com.cloudstore.upload.sizing;

/**
 * Scales the part size with the file: small files use the minimum (cheap to
 * retry on flaky connections), large files use bigger parts so the part count
 * stays around a target and the 10,000-part limit is never reached. Sizes are
 * rounded up to whole MiB.
 */
public class AdaptivePartSizing implements PartSizingStrategy {

    private static final long MIB = 1024 * 1024;

    private final long minPartSize;
    private final int targetParts;
    private final int maxParts;

    public AdaptivePartSizing(long minPartSize, int targetParts, int maxParts) {
        this.minPartSize = Math.max(minPartSize, S3_MIN_PART);
        this.targetParts = targetParts;
        this.maxParts = Math.min(maxParts, S3_MAX_PARTS);
    }

    @Override
    public long partSize(long fileSize) {
        long byTarget = (fileSize + targetParts - 1) / targetParts;
        long byLimit = (fileSize + maxParts - 1) / maxParts;
        long size = Math.max(minPartSize, Math.max(byTarget, byLimit));
        return (size + MIB - 1) / MIB * MIB;
    }
}
