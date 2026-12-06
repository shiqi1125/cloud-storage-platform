package com.cloudstore.upload.domain;

/** A part S3 has accepted; checksum is the base64 SHA-256 of its bytes. */
public record PartInfo(int partNumber, String etag, String checksumSha256, long size) {
}
