package com.cloudstore.search.ingest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CdcEventMapperTest {

    private final ObjectMapper json = new ObjectMapper();

    private JsonNode row(String status, String deleted, String op) throws Exception {
        return json.readTree("""
                {"id":"f1","tenant_id":"t1","folder_id":null,"folder_path":"/docs","name":"plan.pdf",
                 "content_type":"application/pdf","size_bytes":1024,"version":2,"status":"%s",
                 "created_by":"u1","updated_at":"2026-11-02T10:00:00Z","__deleted":"%s","__op":"%s"}
                """.formatted(status, deleted, op));
    }

    @Test
    void activeRowBecomesPartialUpsert() throws Exception {
        var action = CdcEventMapper.map(row("ACTIVE", "false", "u")).orElseThrow();
        assertThat(action).isInstanceOf(CdcEventMapper.Upsert.class);
        var fields = ((CdcEventMapper.Upsert) action).fields();
        assertThat(fields).containsEntry("name", "plan.pdf").containsEntry("size_bytes", 1024L)
                .containsEntry("folder_path", "/docs");
        // never overwrite extracted text, and drop nulls.
        assertThat(fields).doesNotContainKeys("content", "folder_id");
    }

    @Test
    void trashedRowIsRemovedFromIndex() throws Exception {
        assertThat(CdcEventMapper.map(row("TRASHED", "false", "u")).orElseThrow())
                .isInstanceOf(CdcEventMapper.Delete.class);
    }

    @Test
    void deletedRowIsRemovedFromIndex() throws Exception {
        assertThat(CdcEventMapper.map(row("ACTIVE", "true", "d")).orElseThrow())
                .isInstanceOf(CdcEventMapper.Delete.class);
    }

    @Test
    void tombstoneIsIgnored() {
        assertThat(CdcEventMapper.map(null)).isEmpty();
        assertThat(CdcEventMapper.map(json.nullNode())).isEmpty();
    }
}
