package com.cloudstore.search.ingest;

import com.cloudstore.search.config.SearchProperties;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.opensearch.core.BulkResponse;
import org.opensearch.client.opensearch.core.bulk.BulkOperation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Applies index actions with one bulk request per consumed batch. */
@Component
public class IndexWriter {

    private static final Logger log = LoggerFactory.getLogger(IndexWriter.class);

    private final OpenSearchClient client;
    private final SearchProperties props;

    public IndexWriter(OpenSearchClient client, SearchProperties props) {
        this.client = client;
        this.props = props;
    }

    public void apply(List<CdcEventMapper.Action> actions) throws IOException {
        if (actions.isEmpty()) {
            return;
        }
        List<BulkOperation> ops = new ArrayList<>(actions.size());
        for (CdcEventMapper.Action a : actions) {
            if (a instanceof CdcEventMapper.Upsert u) {
                ops.add(upsert(u.id(), u.fields()));
            } else {
                ops.add(BulkOperation.of(o -> o.delete(d -> d.index(props.index()).id(a.id()))));
            }
        }
        BulkResponse resp = client.bulk(b -> b.index(props.index()).operations(ops));
        if (resp.errors()) {
            long failed = resp.items().stream()
                    .filter(i -> i.error() != null && i.status() != 404)   // deleting a missing doc is fine
                    .peek(i -> log.warn("index op failed id={} reason={}", i.id(), i.error().reason()))
                    .count();
            if (failed > 0) {
                // surfacing the error makes the listener retry the batch.
                throw new IOException(failed + " bulk operations failed");
            }
        }
    }

    public void setContent(String id, String tenantId, String content) throws IOException {
        client.bulk(b -> b.index(props.index())
                .operations(upsert(id, Map.of("id", id, "tenant_id", tenantId, "content", content))));
    }

    private BulkOperation upsert(String id, Map<String, Object> fields) {
        return BulkOperation.of(o -> o.update(u -> u.index(props.index()).id(id)
                .document(fields).docAsUpsert(true).retryOnConflict(3)));
    }
}
