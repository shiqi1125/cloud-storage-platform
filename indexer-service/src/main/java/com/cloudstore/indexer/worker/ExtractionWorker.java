package com.cloudstore.indexer.worker;

import com.cloudstore.common.events.FileContentExtractedEvent;
import com.cloudstore.common.events.FileUploadedEvent;
import com.cloudstore.common.events.Topics;
import com.cloudstore.indexer.config.IndexerProperties;
import com.cloudstore.indexer.parse.ContentParser;
import com.cloudstore.indexer.parse.ContentParser.ParsedText;
import com.cloudstore.indexer.parse.ContentParserFactory;
import com.cloudstore.indexer.parse.UnsupportedContentException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.retrytopic.TopicSuffixingStrategy;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Pulls text out of newly uploaded files and publishes it for the search
 * index.
 *
 * <p>Parsing is kept off the upload path: upload-service only registers the
 * file, and this worker picks the event up from Kafka. Failures retry on
 * separate retry topics with growing delays (2s, 6s, 18s), so one slow or
 * broken file never blocks the partition behind it. After the last attempt,
 * or immediately for formats that can never be parsed, the event goes to
 * {@code file.uploaded.DLT} and can be replayed from the admin API.
 */
@Component
public class ExtractionWorker {

    private static final Logger log = LoggerFactory.getLogger(ExtractionWorker.class);

    private final S3Client s3;
    private final ContentParserFactory parsers;
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;
    private final IndexerProperties props;
    private final MeterRegistry meters;
    private final ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor();

    public ExtractionWorker(S3Client s3, ContentParserFactory parsers, KafkaTemplate<String, String> kafka,
                            ObjectMapper json, IndexerProperties props, MeterRegistry meters) {
        this.s3 = s3;
        this.parsers = parsers;
        this.kafka = kafka;
        this.json = json;
        this.props = props;
        this.meters = meters;
    }

    @RetryableTopic(
            attempts = "4",
            backoff = @Backoff(delay = 2000, multiplier = 3.0),
            retryTopicSuffix = ".retry",
            dltTopicSuffix = ".DLT",
            topicSuffixingStrategy = TopicSuffixingStrategy.SUFFIX_WITH_INDEX_VALUE,
            exclude = {UnsupportedContentException.class, com.fasterxml.jackson.core.JsonProcessingException.class})
    @KafkaListener(topics = Topics.FILE_UPLOADED, groupId = "content-indexer", concurrency = "4")
    public void onUploaded(String message) throws Exception {
        FileUploadedEvent e = json.readValue(message, FileUploadedEvent.class);

        Optional<ContentParser> parser = parsers.forType(e.contentType());
        if (parser.isEmpty()) {
            meters.counter("indexer.skipped", "reason", "type").increment();
            return;   // images, archives, video: searchable by name only
        }
        if (e.size() > props.maxFileSize().toBytes()) {
            meters.counter("indexer.skipped", "reason", "size").increment();
            return;
        }

        long start = System.nanoTime();
        ParsedText text = extract(e, parser.get());
        FileContentExtractedEvent out = new FileContentExtractedEvent(e.tenantId(), e.fileId(), text.text(), null,
                text.truncated(), Instant.now());
        kafka.send(Topics.FILE_CONTENT_EXTRACTED, e.fileId().toString(), json.writeValueAsString(out)).get();
        meters.timer("indexer.extract", "parser", parser.get().getClass().getSimpleName())
                .record(System.nanoTime() - start, TimeUnit.NANOSECONDS);
    }

    /** Runs the parser with a time limit so a pathological file cannot hang a consumer thread. */
    private ParsedText extract(FileUploadedEvent e, ContentParser parser) throws Exception {
        Future<ParsedText> f = pool.submit(() -> {
            try (ResponseInputStream<GetObjectResponse> in =
                         s3.getObject(b -> b.bucket(props.bucket()).key(e.objectKey()))) {
                return parser.parse(in, e.contentType().split(";")[0].trim(), props.maxTextChars());
            }
        });
        try {
            return f.get(props.parseTimeout().toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException te) {
            f.cancel(true);
            throw new IllegalStateException("parsing timed out for file " + e.fileId(), te);
        } catch (java.util.concurrent.ExecutionException ee) {
            if (ee.getCause() instanceof Exception cause) {
                throw cause;
            }
            throw ee;
        }
    }

    @DltHandler
    public void onDeadLetter(String message, @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
                             @Header(name = KafkaHeaders.EXCEPTION_MESSAGE, required = false) String error) {
        meters.counter("indexer.dead_lettered").increment();
        log.warn("content extraction gave up topic={} error={} message={}", topic, error, message);
    }
}
