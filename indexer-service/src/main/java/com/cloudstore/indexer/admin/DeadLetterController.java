package com.cloudstore.indexer.admin;

import com.cloudstore.common.events.Topics;
import com.cloudstore.common.security.Role;
import com.cloudstore.common.web.RequireRole;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * Operator endpoints for the dead-letter topic. Replaying moves messages
 * back onto the main topic (after a parser fix, for example) and commits the
 * DLT offsets so each message is replayed once.
 */
@RestController
@RequestMapping("/admin/dlt")
@RequireRole(Role.ADMIN)
public class DeadLetterController {

    private static final String REPLAY_GROUP = "content-indexer-dlt-replay";

    private final ConsumerFactory<String, String> consumers;
    private final KafkaTemplate<String, String> kafka;

    public DeadLetterController(ConsumerFactory<String, String> consumers, KafkaTemplate<String, String> kafka) {
        this.consumers = consumers;
        this.kafka = kafka;
    }

    /** Messages waiting in the DLT that have not been replayed yet. */
    @GetMapping("/pending")
    public Map<String, Long> pending() {
        try (Consumer<String, String> c = replayConsumer()) {
            c.subscribe(List.of(Topics.FILE_UPLOADED_DLT));
            c.poll(Duration.ofSeconds(2));
            long lag = c.assignment().stream().mapToLong(tp -> {
                long end = c.endOffsets(List.of(tp)).get(tp);
                return end - c.position(tp);
            }).sum();
            return Map.of("pending", lag);
        }
    }

    @PostMapping("/replay")
    public Map<String, Integer> replay(@RequestParam(defaultValue = "100") int limit) throws Exception {
        int replayed = 0;
        try (Consumer<String, String> c = replayConsumer()) {
            c.subscribe(List.of(Topics.FILE_UPLOADED_DLT));
            while (replayed < limit) {
                ConsumerRecords<String, String> batch = c.poll(Duration.ofSeconds(2));
                if (batch.isEmpty()) {
                    break;
                }
                for (ConsumerRecord<String, String> r : batch) {
                    if (replayed >= limit) {
                        break;
                    }
                    kafka.send(Topics.FILE_UPLOADED, r.key(), r.value()).get();
                    c.commitSync(Map.of(new org.apache.kafka.common.TopicPartition(r.topic(), r.partition()),
                            new org.apache.kafka.clients.consumer.OffsetAndMetadata(r.offset() + 1)));
                    replayed++;
                }
            }
        }
        return Map.of("replayed", replayed);
    }

    private Consumer<String, String> replayConsumer() {
        Properties overrides = new Properties();
        overrides.put("enable.auto.commit", "false");
        overrides.put("auto.offset.reset", "earliest");
        overrides.put("max.poll.records", "100");
        return consumers.createConsumer(REPLAY_GROUP, null, null, overrides);
    }
}
