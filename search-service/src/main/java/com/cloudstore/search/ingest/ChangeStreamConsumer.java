package com.cloudstore.search.ingest;

import com.cloudstore.common.events.FileContentExtractedEvent;
import com.cloudstore.common.events.Topics;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Keeps the index in sync with the metadata database.
 *
 * <p>File rows arrive through Debezium CDC, so every insert, rename, move,
 * new version, trash or purge shows up in search within seconds without
 * metadata-service doing any dual writes. Batches are collapsed to the last
 * change per file before the bulk request; offsets are committed only after
 * the bulk succeeds, so a crash replays changes instead of losing them.
 */
@Component
public class ChangeStreamConsumer {

    private final IndexWriter writer;
    private final ObjectMapper json;
    private final Counter applied;
    private final MeterRegistry meters;

    public ChangeStreamConsumer(IndexWriter writer, ObjectMapper json, MeterRegistry meters) {
        this.writer = writer;
        this.json = json;
        this.meters = meters;
        this.applied = meters.counter("search.cdc.applied");
    }

    @KafkaListener(topics = Topics.FILES_CDC, groupId = "search-cdc", batch = "true",
            containerFactory = "batchFactory")
    public void onChanges(List<ConsumerRecord<String, String>> records) throws IOException {
        Map<String, CdcEventMapper.Action> latest = new LinkedHashMap<>();
        long newestSourceMs = 0;
        for (ConsumerRecord<String, String> r : records) {
            if (r.value() == null) {
                continue;
            }
            JsonNode row = json.readTree(r.value());
            CdcEventMapper.map(row).ifPresent(a -> latest.put(a.id(), a));
            newestSourceMs = Math.max(newestSourceMs, row.path("__source_ts_ms").asLong(0));
        }
        writer.apply(new ArrayList<>(latest.values()));
        applied.increment(latest.size());
        if (newestSourceMs > 0) {
            // end-to-end lag from the database commit to the index.
            meters.timer("search.cdc.lag")
                    .record(Duration.ofMillis(Math.max(0, Instant.now().toEpochMilli() - newestSourceMs)));
        }
    }

    @KafkaListener(topics = Topics.FILE_CONTENT_EXTRACTED, groupId = "search-content")
    public void onContent(String value) throws IOException {
        FileContentExtractedEvent e = json.readValue(value, FileContentExtractedEvent.class);
        writer.setContent(e.fileId().toString(), e.tenantId().toString(), e.text());
    }
}
