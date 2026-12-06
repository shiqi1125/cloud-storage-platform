package com.cloudstore.indexer.parse;

/**
 * The file cannot be parsed and never will be (unknown format, encrypted,
 * corrupt). Not retried: the message goes straight to the dead-letter topic.
 */
public class UnsupportedContentException extends RuntimeException {
    public UnsupportedContentException(String message, Throwable cause) {
        super(message, cause);
    }
}
