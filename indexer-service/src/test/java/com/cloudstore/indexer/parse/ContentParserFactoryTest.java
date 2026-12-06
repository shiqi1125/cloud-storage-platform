package com.cloudstore.indexer.parse;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ContentParserFactoryTest {

    private final ContentParserFactory factory =
            new ContentParserFactory(List.of(new PlainTextParser(), new TikaContentParser()));

    @Test
    void picksParserByContentType() {
        assertThat(factory.forType("text/plain; charset=utf-8")).get().isInstanceOf(PlainTextParser.class);
        assertThat(factory.forType("application/json")).get().isInstanceOf(PlainTextParser.class);
        assertThat(factory.forType("application/pdf")).get().isInstanceOf(TikaContentParser.class);
        assertThat(factory.forType("image/png")).isEmpty();
        assertThat(factory.forType(null)).isEmpty();
    }

    @Test
    void plainTextIsTruncatedAtLimit() throws Exception {
        String body = "x".repeat(10_000);
        var parsed = new PlainTextParser().parse(
                new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)), "text/plain", 100);
        assertThat(parsed.text()).hasSize(100);
        assertThat(parsed.truncated()).isTrue();
    }

    @Test
    void shortTextIsNotTruncated() throws Exception {
        var parsed = new PlainTextParser().parse(
                new ByteArrayInputStream("hello".getBytes(StandardCharsets.UTF_8)), "text/plain", 100);
        assertThat(parsed.text()).isEqualTo("hello");
        assertThat(parsed.truncated()).isFalse();
    }
}
