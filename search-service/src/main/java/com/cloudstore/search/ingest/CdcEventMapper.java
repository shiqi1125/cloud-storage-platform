package com.cloudstore.search.ingest;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Turns a Debezium change event for the files table into an index action.
 *
 * <p>The connector uses the ExtractNewRecordState transform with
 * delete.handling.mode=rewrite, so each value is the flat row after the
 * change plus {@code __op} and {@code __deleted}. Trashed files and deleted
 * rows are removed from the index; everything else is upserted as a partial
 * document so text added by the content indexer is kept.
 */
public final class CdcEventMapper {

    public sealed interface Action permits Upsert, Delete {
        String id();
    }

    public record Upsert(String id, Map<String, Object> fields) implements Action {
    }

    public record Delete(String id) implements Action {
    }

    private CdcEventMapper() {
    }

    public static Optional<Action> map(JsonNode row) {
        if (row == null || row.isNull() || !row.hasNonNull("id")) {
            return Optional.empty();   // tombstone; the delete event before it did the work
        }
        String id = row.get("id").asText();
        boolean deleted = "true".equals(text(row, "__deleted")) || "d".equals(text(row, "__op"));
        if (deleted || "TRASHED".equals(text(row, "status"))) {
            return Optional.of(new Delete(id));
        }
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("id", id);
        doc.put("tenant_id", text(row, "tenant_id"));
        doc.put("folder_id", text(row, "folder_id"));
        doc.put("folder_path", text(row, "folder_path"));
        doc.put("name", text(row, "name"));
        doc.put("content_type", text(row, "content_type"));
        doc.put("size_bytes", row.path("size_bytes").asLong());
        doc.put("version", row.path("version").asInt());
        doc.put("created_by", text(row, "created_by"));
        doc.put("updated_at", text(row, "updated_at"));
        doc.values().removeIf(v -> v == null);
        return Optional.of(new Upsert(id, doc));
    }

    private static String text(JsonNode row, String field) {
        JsonNode v = row.get(field);
        return v == null || v.isNull() ? null : v.asText();
    }
}
