package com.cloudstore.metadata.events;

import com.cloudstore.common.events.FileUploadedEvent;

/** Raised inside the registering transaction; published to Kafka after commit. */
public record FileRegistered(FileUploadedEvent event) {
}
