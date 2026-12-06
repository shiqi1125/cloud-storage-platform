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

/**
 * Creates the files index on startup if it does not exist. The mapping
 * (analyzers for name prefixes and folder paths) lives in
 * resources/opensearch/files-index.json.
 */
@Component
public class IndexInitializer {

    private static final Logger log = LoggerFactory.getLogger(IndexInitializer.class);

    private final OpenSearchClient client;
    private final SearchProperties props;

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
            try (InputStream body = getClass().getResourceAsStream("/opensearch/files-index.json")) {
                client.indices().create(c -> c.index(props.index()).withJson(body));
            }
            log.info("created index {}", props.index());
        } catch (IOException e) {
            throw new UncheckedIOException("could not create index " + props.index(), e);
        }
    }
}
