package com.cloudstore.search.mcp;

import com.cloudstore.common.tenant.TenantContext;
import com.cloudstore.search.api.Dtos.Hit;
import com.cloudstore.search.api.Dtos.SearchQuery;
import com.cloudstore.search.api.Dtos.SearchResult;
import com.cloudstore.search.api.Dtos.Sort;
import com.cloudstore.search.service.SearchService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

/**
 * Search exposed as MCP tools, so an LLM file assistant can find documents
 * and pull relevant passages for retrieval-augmented answers. Calls run with
 * the caller's tenant, exactly like the REST API: the assistant can only see
 * what the signed-in user can see.
 */
@Component
public class FileSearchTools {

    private final SearchService search;

    public FileSearchTools(SearchService search) {
        this.search = search;
    }

    public record ToolHit(String fileId, String name, String folder, String contentType, String updatedAt,
                          List<String> passages) {
    }

    @Tool(name = "search_files", description = "Full-text search over the user's files by name and content. "
            + "Returns the best matching files with short matching passages.")
    public List<ToolHit> searchFiles(
            @ToolParam(description = "Search terms") String query,
            @ToolParam(description = "Only files under this folder path, e.g. /reports", required = false)
            String folder,
            @ToolParam(description = "Maximum number of files, 1-20", required = false) Integer limit) {
        int n = limit == null ? 8 : Math.max(1, Math.min(limit, 20));
        SearchResult r = search.search(TenantContext.tenantId(),
                new SearchQuery(query, folder, null, null, null, null, null, Sort.RELEVANCE, 0, n));
        return r.hits().stream().map(FileSearchTools::toToolHit).toList();
    }

    @Tool(name = "recent_files", description = "Files modified in the last N days, newest first.")
    public List<ToolHit> recentFiles(
            @ToolParam(description = "Look-back window in days, 1-90") int days,
            @ToolParam(description = "Optional content type filter, e.g. application/pdf", required = false)
            String contentType) {
        Instant since = Instant.now().minus(Math.max(1, Math.min(days, 90)), ChronoUnit.DAYS);
        SearchResult r = search.search(TenantContext.tenantId(), new SearchQuery(null, null,
                contentType == null ? null : List.of(contentType), since, null, null, null, Sort.UPDATED, 0, 20));
        return r.hits().stream().map(FileSearchTools::toToolHit).toList();
    }

    private static ToolHit toToolHit(Hit h) {
        Map<String, List<String>> hl = h.highlights() == null ? Map.of() : h.highlights();
        return new ToolHit(h.id(), h.name(), h.folderPath(), h.contentType(), h.updatedAt(),
                hl.getOrDefault("content", List.of()));
    }
}
