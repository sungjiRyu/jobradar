package com.jobradar.backend.rag.config;

import com.jobradar.backend.global.config.LocalEnvReader;
import com.jobradar.backend.global.exception.CustomException;
import com.jobradar.backend.global.exception.ErrorCode;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Slf4j
@Getter
@Component
public class PineconeProperties {

    private final String apiKey;
    private final String indexHost;
    private final String indexName;
    private final String namespace;
    private final String apiVersion;

    public PineconeProperties(
            @Value("${rag.pinecone.api-key:${PINECONE_API_KEY:}}") String apiKey,
            @Value("${rag.pinecone.index-host:${PINECONE_INDEX_HOST:}}") String indexHost,
            @Value("${rag.pinecone.index-name:${PINECONE_INDEX_NAME:}}") String indexName,
            @Value("${rag.pinecone.namespace:${PINECONE_NAMESPACE:job-posts}}") String namespace,
            @Value("${rag.pinecone.api-version:${PINECONE_API_VERSION:2025-10}}") String apiVersion,
            LocalEnvReader localEnvReader
    ) {
        this.apiKey = localEnvReader.firstNonBlank(apiKey, "PINECONE_API_KEY");
        this.indexHost = localEnvReader.firstNonBlank(indexHost, "PINECONE_INDEX_HOST");
        this.indexName = localEnvReader.firstNonBlank(indexName, "PINECONE_INDEX_NAME");
        this.namespace = resolveWithDefault(namespace, "PINECONE_NAMESPACE", "job-posts", localEnvReader);
        this.apiVersion = resolveWithDefault(apiVersion, "PINECONE_API_VERSION", "2025-10", localEnvReader);

        if (!isConfigured()) {
            log.warn("[Pinecone] API key 또는 index host가 없어 RAG 기능이 비활성 상태입니다.");
        }
    }

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank()
                && indexHost != null && !indexHost.isBlank();
    }

    public void requireConfigured() {
        if (!isConfigured()) {
            throw new CustomException(ErrorCode.CHAT_SERVICE_UNAVAILABLE);
        }
    }

    public String baseUrl() {
        requireConfigured();
        String host = indexHost.strip();
        if (host.startsWith("https://") || host.startsWith("http://")) {
            return host.endsWith("/") ? host.substring(0, host.length() - 1) : host;
        }
        return "https://" + host;
    }

    private String resolveWithDefault(
            String configuredValue,
            String environmentKey,
            String defaultValue,
            LocalEnvReader localEnvReader
    ) {
        if (configuredValue != null && !configuredValue.isBlank()
                && !configuredValue.equals(defaultValue)) {
            return configuredValue.strip();
        }
        String localValue = localEnvReader.get(environmentKey);
        return localValue == null || localValue.isBlank() ? defaultValue : localValue.strip();
    }
}
