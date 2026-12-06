package com.cloudstore.search.service;

import com.cloudstore.search.api.Dtos.Facets;
import com.cloudstore.search.api.Dtos.Hit;
import com.cloudstore.search.api.Dtos.SearchQuery;
import com.cloudstore.search.api.Dtos.SearchResult;
import com.cloudstore.search.config.SearchProperties;
import com.cloudstore.search.index.FileDocument;
import org.opensearch.client.json.JsonData;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.opensearch._types.FieldValue;
import org.opensearch.client.opensearch._types.SortOrder;
import org.opensearch.client.opensearch._types.query_dsl.BoolQuery;
import org.opensearch.client.opensearch._types.query_dsl.Query;
import org.opensearch.client.opensearch._types.query_dsl.TextQueryType;
import org.opensearch.client.opensearch.core.SearchRequest;
import org.opensearch.client.opensearch.core.SearchResponse;
import org.opensearch.client.opensearch.core.search.HighlightField;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Queries the files index. Every query is filtered by tenant id in a
 * non-scoring filter clause, so results can never cross tenants and the
 * filter is cached by OpenSearch.
 */
@Service
public class SearchService {

    private final OpenSearchClient client;
    private final SearchProperties props;

    public SearchService(OpenSearchClient client, SearchProperties props) {
        this.client = client;
        this.props = props;
    }

    public SearchResult search(UUID tenantId, SearchQuery q) {
        int size = Math.max(1, Math.min(q.size(), props.maxPageSize()));
        int from = Math.max(0, q.page()) * size;

        SearchRequest.Builder req = new SearchRequest.Builder()
                .index(props.index())
                .query(Query.of(qb -> qb.bool(buildQuery(tenantId, q))))
                .from(from)
                .size(size)
                .trackTotalHits(t -> t.enabled(true))
                .source(s -> s.filter(f -> f.excludes("content")))
                .highlight(h -> h
                        .preTags("<em>").postTags("</em>")
                        .fields("name", HighlightField.of(f -> f.numberOfFragments(0)))
                        .fields("content", HighlightField.of(f -> f.fragmentSize(160).numberOfFragments(2))));

        switch (q.sort() == null ? com.cloudstore.search.api.Dtos.Sort.RELEVANCE : q.sort()) {
            case UPDATED -> req.sort(s -> s.field(f -> f.field("updated_at").order(SortOrder.Desc)));
            case SIZE -> req.sort(s -> s.field(f -> f.field("size_bytes").order(SortOrder.Desc)));
            case NAME -> req.sort(s -> s.field(f -> f.field("name.keyword").order(SortOrder.Asc)));
            case RELEVANCE -> {
                // score first, newest wins ties.
                req.sort(s -> s.score(sc -> sc.order(SortOrder.Desc)));
                req.sort(s -> s.field(f -> f.field("updated_at").order(SortOrder.Desc)));
            }
        }

        try {
            SearchResponse<FileDocument> resp = client.search(req.build(), FileDocument.class);
            List<Hit> hits = new ArrayList<>();
            resp.hits().hits().forEach(h -> {
                FileDocument d = h.source();
                if (d != null) {
                    hits.add(new Hit(d.id(), d.name(), d.folderPath(), d.contentType(), d.sizeBytes(), d.updatedAt(),
                            h.score() == null ? 0 : h.score(), h.highlight()));
                }
            });
            long total = resp.hits().total() == null ? hits.size() : resp.hits().total().value();
            return new SearchResult(hits, total, q.page(), size, resp.took());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** File names starting with the typed prefix, for search-as-you-type. */
    public List<String> suggest(UUID tenantId, String prefix, int limit) {
        try {
            SearchResponse<FileDocument> resp = client.search(s -> s
                    .index(props.index())
                    .size(Math.min(limit, 20))
                    .source(src -> src.filter(f -> f.includes("name")))
                    .query(qb -> qb.bool(b -> b
                            .filter(tenantFilter(tenantId))
                            .must(m -> m.match(mt -> mt.field("name.prefix").query(FieldValue.of(prefix)))))),
                    FileDocument.class);
            return resp.hits().hits().stream()
                    .map(h -> h.source() == null ? null : h.source().name())
                    .filter(n -> n != null)
                    .distinct()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Counts by content type and top-level folder for the filter sidebar. */
    public Facets facets(UUID tenantId) {
        try {
            SearchResponse<Void> resp = client.search(s -> s
                    .index(props.index())
                    .size(0)
                    .query(qb -> qb.bool(b -> b.filter(tenantFilter(tenantId))))
                    .aggregations("types", a -> a.terms(t -> t.field("content_type").size(20)))
                    .aggregations("folders", a -> a.terms(t -> t.field("folder_path").size(20))),
                    Void.class);
            return new Facets(buckets(resp, "types"), buckets(resp, "folders"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private BoolQuery buildQuery(UUID tenantId, SearchQuery q) {
        BoolQuery.Builder b = new BoolQuery.Builder().filter(tenantFilter(tenantId));
        if (q.q() != null && !q.q().isBlank()) {
            b.must(m -> m.multiMatch(mm -> mm
                    .query(q.q())
                    .type(TextQueryType.BestFields)
                    .fields("name^4", "name.prefix^2", "content")
                    .fuzziness("AUTO")
                    .prefixLength(2)));
        }
        if (q.folder() != null && !q.folder().isBlank()) {
            b.filter(f -> f.term(t -> t.field("folder_path.tree").value(FieldValue.of(q.folder()))));
        }
        if (q.types() != null && !q.types().isEmpty()) {
            List<FieldValue> types = q.types().stream().map(FieldValue::of).toList();
            b.filter(f -> f.terms(t -> t.field("content_type").terms(v -> v.value(types))));
        }
        if (q.modifiedAfter() != null || q.modifiedBefore() != null) {
            b.filter(f -> f.range(r -> {
                r.field("updated_at");
                if (q.modifiedAfter() != null) {
                    r.gte(JsonData.of(q.modifiedAfter().toString()));
                }
                if (q.modifiedBefore() != null) {
                    r.lt(JsonData.of(q.modifiedBefore().toString()));
                }
                return r;
            }));
        }
        if (q.minSize() != null || q.maxSize() != null) {
            b.filter(f -> f.range(r -> {
                r.field("size_bytes");
                if (q.minSize() != null) {
                    r.gte(JsonData.of(q.minSize()));
                }
                if (q.maxSize() != null) {
                    r.lte(JsonData.of(q.maxSize()));
                }
                return r;
            }));
        }
        return b.build();
    }

    private static Query tenantFilter(UUID tenantId) {
        return Query.of(f -> f.term(t -> t.field("tenant_id").value(FieldValue.of(tenantId.toString()))));
    }

    private static Map<String, Long> buckets(SearchResponse<Void> resp, String name) {
        Map<String, Long> out = new LinkedHashMap<>();
        var agg = resp.aggregations().get(name);
        if (agg != null && agg.isSterms()) {
            agg.sterms().buckets().array().forEach(b -> out.put(b.key(), b.docCount()));
        }
        return out;
    }
}
