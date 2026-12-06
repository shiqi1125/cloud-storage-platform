package com.cloudstore.indexer.parse;

import java.io.InputStream;

/** Extracts plain text from one family of file formats. */
public interface ContentParser {

    boolean supports(String contentType);

    /** Returns at most maxChars characters of text. */
    ParsedText parse(InputStream in, String contentType, int maxChars) throws Exception;

    record ParsedText(String text, boolean truncated) {
    }
}
