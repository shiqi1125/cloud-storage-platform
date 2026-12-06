package com.cloudstore.indexer.parse;

import org.apache.tika.exception.EncryptedDocumentException;
import org.apache.tika.exception.WriteLimitReachedException;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.sax.BodyContentHandler;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.Set;

/** PDF and office documents through Apache Tika. */
@Component
@Order(2)
public class TikaContentParser implements ContentParser {

    private static final Set<String> TYPES = Set.of(
            "application/pdf",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.ms-powerpoint",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/rtf",
            "application/vnd.oasis.opendocument.text",
            "application/epub+zip");

    private final AutoDetectParser parser = new AutoDetectParser();

    @Override
    public boolean supports(String contentType) {
        return TYPES.contains(contentType);
    }

    @Override
    public ParsedText parse(InputStream in, String contentType, int maxChars) throws Exception {
        BodyContentHandler handler = new BodyContentHandler(maxChars);
        Metadata md = new Metadata();
        md.set(Metadata.CONTENT_TYPE, contentType);
        try {
            parser.parse(in, handler, md, new ParseContext());
            return new ParsedText(handler.toString().strip(), false);
        } catch (EncryptedDocumentException e) {
            throw new UnsupportedContentException("document is encrypted", e);
        } catch (Exception e) {
            if (WriteLimitReachedException.isWriteLimitReached(e)) {
                return new ParsedText(handler.toString().strip(), true);
            }
            throw e;
        }
    }
}
