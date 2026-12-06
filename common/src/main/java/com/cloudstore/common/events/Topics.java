package com.cloudstore.common.events;

/** Kafka topic names shared between producers and consumers. */
public final class Topics {
    /** Debezium change events for the metadata database's files table. */
    public static final String FILES_CDC = "cdc.storage.public.files";
    /** A file's bytes are in object storage and ready for content extraction. */
    public static final String FILE_UPLOADED = "file.uploaded";
    /** Extracted text for a file, consumed by the search indexer. */
    public static final String FILE_CONTENT_EXTRACTED = "file.content.extracted";
    /** Dead-letter topic for uploads whose content could not be extracted. */
    public static final String FILE_UPLOADED_DLT = FILE_UPLOADED + ".DLT";

    private Topics() {
    }
}
