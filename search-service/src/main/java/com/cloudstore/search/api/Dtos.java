package com.cloudstore.search.api;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class Dtos {

    private Dtos() {
    }

    public enum Sort { RELEVANCE, UPDATED, SIZE, NAME }

    /** All filters are optional; q may be empty to browse with filters only. */
    public record SearchQuery(String q, String folder, List<String> types, Instant modifiedAfter,
                              Instant modifiedBefore, Long minSize, Long maxSize, Sort sort, int page,
                              int size) {
    }

    public record Hit(String id, String name, String folderPath, String contentType, Long size,
                      String updatedAt, double score, Map<String, List<String>> highlights) {
    }

    public record SearchResult(List<Hit> hits, long total, int page, int size, long tookMs) {
    }

    public record Facets(Map<String, Long> contentTypes, Map<String, Long> folders) {
    }
}
