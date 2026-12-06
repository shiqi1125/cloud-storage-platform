package com.cloudstore.upload.sizing;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class PartSizingTest {

    private static final long MIB = 1024 * 1024;
    private static final long GIB = 1024 * MIB;

    @ParameterizedTest
    @ValueSource(longs = {0, 1, 5 * MIB, 100 * MIB, GIB, 20 * GIB, 48 * GIB})
    void adaptiveStaysWithinS3Limits(long fileSize) {
        PartSizingStrategy s = new AdaptivePartSizing(8 * MIB, 1_000, 10_000);
        long part = s.partSize(fileSize);
        assertThat(part).isGreaterThanOrEqualTo(PartSizingStrategy.S3_MIN_PART);
        assertThat(part % MIB).isZero();
        assertThat(s.partCount(fileSize, part)).isBetween(1, 10_000);
    }

    @Test
    void adaptiveUsesMinimumForSmallFiles() {
        PartSizingStrategy s = new AdaptivePartSizing(8 * MIB, 1_000, 10_000);
        assertThat(s.partSize(50 * MIB)).isEqualTo(8 * MIB);
        assertThat(s.partCount(50 * MIB, 8 * MIB)).isEqualTo(7);
    }

    @Test
    void adaptiveGrowsPartsForLargeFiles() {
        PartSizingStrategy s = new AdaptivePartSizing(8 * MIB, 1_000, 10_000);
        long part = s.partSize(20 * GIB);
        assertThat(part).isEqualTo(21 * MIB);
        assertThat(s.partCount(20 * GIB, part)).isLessThanOrEqualTo(1_000);
    }

    @Test
    void fixedGrowsOnlyWhenPartLimitWouldBeExceeded() {
        PartSizingStrategy s = new FixedPartSizing(16 * MIB, 10_000);
        assertThat(s.partSize(GIB)).isEqualTo(16 * MIB);
        long huge = 10_000L * 16 * MIB + 1;
        assertThat(s.partCount(huge, s.partSize(huge))).isLessThanOrEqualTo(10_000);
    }

    @Test
    void factoryBuildsConfiguredStrategy() {
        assertThat(PartSizingFactory.create("fixed", 16 * MIB, 8 * MIB, 10_000)).isInstanceOf(FixedPartSizing.class);
        assertThat(PartSizingFactory.create("adaptive", 16 * MIB, 8 * MIB, 10_000))
                .isInstanceOf(AdaptivePartSizing.class);
    }
}
