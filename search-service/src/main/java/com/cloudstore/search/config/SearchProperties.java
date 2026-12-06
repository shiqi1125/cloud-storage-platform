package com.cloudstore.search.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "search")
public record SearchProperties(String opensearchHost, int opensearchPort, String opensearchScheme, String index,
                               int shards, int replicas, int maxPageSize) {
}
