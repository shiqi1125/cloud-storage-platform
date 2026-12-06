package com.cloudstore.indexer.parse;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Picks the first parser (by @Order) that handles a content type. */
@Component
public class ContentParserFactory {

    private final List<ContentParser> parsers;

    public ContentParserFactory(List<ContentParser> parsers) {
        this.parsers = parsers;
    }

    public Optional<ContentParser> forType(String contentType) {
        if (contentType == null) {
            return Optional.empty();
        }
        String base = contentType.split(";")[0].trim().toLowerCase(Locale.ROOT);
        return parsers.stream().filter(p -> p.supports(base)).findFirst();
    }
}
