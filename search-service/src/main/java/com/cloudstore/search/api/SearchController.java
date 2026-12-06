package com.cloudstore.search.api;

import com.cloudstore.common.tenant.TenantContext;
import com.cloudstore.search.api.Dtos.Facets;
import com.cloudstore.search.api.Dtos.SearchQuery;
import com.cloudstore.search.api.Dtos.SearchResult;
import com.cloudstore.search.service.SearchService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/search")
public class SearchController {

    private final SearchService search;

    public SearchController(SearchService search) {
        this.search = search;
    }

    @GetMapping
    public SearchResult search(@RequestParam(required = false) String q,
                               @RequestParam(required = false) String folder,
                               @RequestParam(required = false) List<String> type,
                               @RequestParam(required = false)
                               @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant modifiedAfter,
                               @RequestParam(required = false)
                               @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant modifiedBefore,
                               @RequestParam(required = false) Long minSize,
                               @RequestParam(required = false) Long maxSize,
                               @RequestParam(defaultValue = "RELEVANCE") Dtos.Sort sort,
                               @RequestParam(defaultValue = "0") int page,
                               @RequestParam(defaultValue = "20") int size) {
        return search.search(TenantContext.tenantId(), new SearchQuery(q, folder, type, modifiedAfter,
                modifiedBefore, minSize, maxSize, sort, page, size));
    }

    @GetMapping("/suggest")
    public List<String> suggest(@RequestParam String prefix, @RequestParam(defaultValue = "8") int limit) {
        return search.suggest(TenantContext.tenantId(), prefix, limit);
    }

    @GetMapping("/facets")
    public Facets facets() {
        return search.facets(TenantContext.tenantId());
    }
}
