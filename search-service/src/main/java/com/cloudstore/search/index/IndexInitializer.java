package com.cloudstore.search.index;

import com.cloudstore.search.config.SearchProperties;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Creates the files index on startup if it does not exist. The mapping
 * (analyzers for name prefixes and folder paths) lives in
 * resources/opensearch/files-index.json and is sent as-is, so it can be
 * edited and reviewed as plain JSON.
 */
@Component
public class IndexInitializer {

    private static final Logger log = LoggerFactory.getLogger(IndexInitializer.class);

    private final OpenSearchClient client;
    private final SearchProperties props;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public IndexInitializer(OpenSearchClient client, SearchProperties props) {
        this.client = client;
        this.props = props;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void ensureIndex() {
        try {
            if (client.indices().exists(e -> e.index(props.index())).value()) {
                return;
            }
            byte[] mapping;
            try (InputStream in = getClass().getResourceAsStream("/opensearch/files-index.json")) {
                if (in == null) {
                    throw new IllegalStateException("files-index.json missing from the classpath");
                }
                mapping = in.readAllBytes();
            }
            URI uri = URI.create(props.opensearchScheme() + "://" + props.opensearchHost() + ":"
                    + props.opensearchPort() + "/" + props.index());
            HttpRequest req = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(30))
                    .header("Content-Type", "application/json")
                    .PUT(HttpRequest.BodyPublishers.ofByteArray(mapping))
                    .build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            // 400 resource_already_exists: another replica created it first.
            if (resp.statusCode() >= 300 && !resp.body().contains("resource_already_exists_exception")) {
                throw new IllegalStateException("creating index " + props.index() + " failed: "
                        + resp.statusCode() + " " + resp.body());
            }
            log.info("created index {}", props.index());
        } catch (IOException e) {
            throw new UncheckedIOException("could not create index " + props.index(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while creating index", e);
        }
    }
}
