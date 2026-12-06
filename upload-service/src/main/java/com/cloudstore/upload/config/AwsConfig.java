package com.cloudstore.upload.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;

@Configuration
public class AwsConfig {

    @Bean
    public S3Client s3Client(UploadProperties props) {
        var b = S3Client.builder().region(Region.of(props.region()));
        if (hasEndpoint(props)) {
            b.endpointOverride(URI.create(props.endpoint()))
                    .serviceConfiguration(pathStyle());
        }
        return b.build();
    }

    @Bean
    public S3Presigner s3Presigner(UploadProperties props) {
        var b = S3Presigner.builder().region(Region.of(props.region()));
        if (hasEndpoint(props)) {
            b.endpointOverride(URI.create(props.endpoint())).serviceConfiguration(pathStyle());
        }
        return b.build();
    }

    private static boolean hasEndpoint(UploadProperties props) {
        return props.endpoint() != null && !props.endpoint().isBlank();
    }

    private static S3Configuration pathStyle() {
        return S3Configuration.builder().pathStyleAccessEnabled(true).build();
    }
}
