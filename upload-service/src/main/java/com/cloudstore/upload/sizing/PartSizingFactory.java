package com.cloudstore.upload.sizing;

import com.cloudstore.upload.config.UploadProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Builds the configured part sizing strategy. */
@Configuration
public class PartSizingFactory {

    static final int TARGET_PARTS = 1_000;

    @Bean
    public PartSizingStrategy partSizingStrategy(UploadProperties props) {
        return create(props.partSizing(), props.fixedPartSize().toBytes(), props.minPartSize().toBytes(),
                props.maxParts());
    }

    public static PartSizingStrategy create(String kind, long fixedPartSize, long minPartSize, int maxParts) {
        return switch (kind) {
            case "fixed" -> new FixedPartSizing(fixedPartSize, maxParts);
            case "adaptive" -> new AdaptivePartSizing(minPartSize, TARGET_PARTS, maxParts);
            default -> throw new IllegalArgumentException("unknown part sizing strategy: " + kind);
        };
    }
}
