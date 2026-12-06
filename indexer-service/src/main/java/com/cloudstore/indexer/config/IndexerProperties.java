package com.cloudstore.indexer.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.time.Duration;

/**
 * @param maxFileSize  larger files are indexed by name only
 * @param maxTextChars extracted text is truncated to this many characters
 * @param parseTimeout a parser running longer than this is abandoned
 */
@ConfigurationProperties(prefix = "indexer")
public record IndexerProperties(String bucket, String region, String endpoint, DataSize maxFileSize,
                                int maxTextChars, Duration parseTimeout) {
}
