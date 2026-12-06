package com.cloudstore.metadata.config;

import com.cloudstore.metadata.storage.LocalStorageBackend;
import com.cloudstore.metadata.storage.S3StorageBackend;
import com.cloudstore.metadata.storage.StorageBackend;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.StorageClass;

import java.net.URI;
import java.nio.file.Path;

@Configuration
public class StorageConfig {

    @Bean
    @Profile("!local")
    public S3Client s3Client(MetadataProperties props) {
        var builder = S3Client.builder().region(Region.of(props.region()));
        if (props.endpoint() != null && !props.endpoint().isBlank()) {
            // MinIO in docker-compose needs path-style addressing.
            builder.endpointOverride(URI.create(props.endpoint()))
                    .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build());
        }
        return builder.build();
    }

    @Bean
    @Profile("!local")
    public StorageBackend standardBackend(S3Client s3, MetadataProperties props) {
        return new S3StorageBackend("STANDARD", s3, props.bucket(), StorageClass.STANDARD);
    }

    @Bean
    @Profile("!local")
    public StorageBackend infrequentAccessBackend(S3Client s3, MetadataProperties props) {
        return new S3StorageBackend("STANDARD_IA", s3, props.bucket(), StorageClass.STANDARD_IA);
    }

    @Bean
    @Profile("local")
    public StorageBackend localBackend() {
        return new LocalStorageBackend(Path.of(System.getProperty("java.io.tmpdir"), "cloudstore"));
    }
}
