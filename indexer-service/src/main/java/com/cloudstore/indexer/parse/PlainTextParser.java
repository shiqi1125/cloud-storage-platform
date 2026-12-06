package com.cloudstore.indexer.parse;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/** Text-like formats are read directly; no need to go through Tika. */
@Component
@Order(1)
public class PlainTextParser implements ContentParser {

    private static final Set<String> TYPES = Set.of("application/json", "application/xml", "application/x-yaml",
            "application/javascript", "application/sql");

    @Override
    public boolean supports(String contentType) {
        return contentType.startsWith("text/") || TYPES.contains(contentType);
    }

    @Override
    public ParsedText parse(InputStream in, String contentType, int maxChars) throws Exception {
        StringBuilder sb = new StringBuilder();
        char[] buf = new char[8192];
        try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            int n;
            while ((n = r.read(buf)) > 0) {
                int take = Math.min(n, maxChars - sb.length());
                sb.append(buf, 0, take);
                if (sb.length() >= maxChars) {
                    return new ParsedText(sb.toString(), true);
                }
            }
        }
        return new ParsedText(sb.toString(), false);
    }
}
