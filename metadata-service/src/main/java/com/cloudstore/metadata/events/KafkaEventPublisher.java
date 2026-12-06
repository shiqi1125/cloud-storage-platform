package com.cloudstore.metadata.events;

import com.cloudstore.common.events.FileUploadedEvent;
import com.cloudstore.common.events.Topics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Publishes upload events only after the file row is committed, so the
 * content indexer never sees a file the database does not have yet. The
 * message key is the file id: all events for a file land on one partition
 * and are processed in order.
 */
@Component
public class KafkaEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaEventPublisher.class);

    private final KafkaTemplate<String, FileUploadedEvent> kafka;

    public KafkaEventPublisher(KafkaTemplate<String, FileUploadedEvent> kafka) {
        this.kafka = kafka;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRegistered(FileRegistered registered) {
        FileUploadedEvent e = registered.event();
        kafka.send(Topics.FILE_UPLOADED, e.fileId().toString(), e).whenComplete((res, err) -> {
            if (err != null) {
                // the nightly reconcile job re-publishes files that never got indexed.
                log.error("failed to publish upload event file={}", e.fileId(), err);
            }
        });
    }
}
