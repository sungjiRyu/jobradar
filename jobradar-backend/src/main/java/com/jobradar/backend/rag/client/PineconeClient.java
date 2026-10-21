package com.jobradar.backend.rag.client;

import com.jobradar.backend.global.exception.CustomException;
import com.jobradar.backend.global.exception.ErrorCode;
import com.jobradar.backend.rag.config.PineconeProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
public class PineconeClient {

    private static final MediaType NDJSON = MediaType.parseMediaType("application/x-ndjson");
    private static final int LIST_PAGE_SIZE = 100;

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final PineconeProperties properties;

    public PineconeClient(
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper,
            PineconeProperties properties
    ) {
        this.restClient = restClientBuilder.build();
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public void upsert(List<PineconeIndexRecord> records) {
        if (records.isEmpty()) {
            return;
        }

        try {
            StringBuilder body = new StringBuilder();
            for (PineconeIndexRecord record : records) {
                body.append(objectMapper.writeValueAsString(toFields(record))).append('\n');
            }

            restClient.post()
                    .uri(recordsUri("upsert"))
                    .headers(this::addHeaders)
                    .contentType(NDJSON)
                    .body(body.toString().getBytes(StandardCharsets.UTF_8))
                    .retrieve()
                    .toBodilessEntity();
        } catch (JacksonException e) {
            log.error("[Pinecone] upsert 요청 직렬화 실패: {}", e.getMessage());
            throw unavailable();
        } catch (RestClientResponseException e) {
            throw externalFailure("upsert", e);
        } catch (ResourceAccessException e) {
            throw connectionFailure("upsert", e);
        }
    }

    public List<PineconeSearchHit> search(String query, int topK) {
        Map<String, Object> body = Map.of(
                "query", Map.of(
                        "inputs", Map.of("text", query),
                        "top_k", topK
                ),
                "fields", List.of("jobId", "text")
        );

        try {
            JsonNode response = restClient.post()
                    .uri(recordsUri("search"))
                    .headers(this::addHeaders)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);

            List<PineconeSearchHit> hits = new ArrayList<>();
            if (response == null) {
                return hits;
            }
            for (JsonNode hit : response.path("result").path("hits")) {
                JsonNode fields = hit.path("fields");
                if (!fields.path("jobId").canConvertToLong()) {
                    continue;
                }
                hits.add(new PineconeSearchHit(
                        hit.path("_id").asString(),
                        fields.path("jobId").asLong(),
                        hit.path("_score").asDouble(),
                        fields.path("text").asString("")
                ));
            }
            return hits;
        } catch (RestClientResponseException e) {
            throw externalFailure("search", e);
        } catch (ResourceAccessException e) {
            throw connectionFailure("search", e);
        } catch (RestClientException e) {
            throw responseFailure("search", e);
        }
    }

    public Map<String, String> fetchContentHashes(List<String> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }

        URI uri = UriComponentsBuilder.fromUriString(properties.baseUrl())
                .path("/vectors/fetch")
                .queryParam("ids", ids.toArray())
                .queryParam("namespace", properties.getNamespace())
                .build()
                .encode()
                .toUri();

        try {
            JsonNode response = restClient.get()
                    .uri(uri)
                    .headers(this::addHeaders)
                    .retrieve()
                    .body(JsonNode.class);

            Map<String, String> hashes = new HashMap<>();
            if (response == null) {
                return hashes;
            }
            response.path("vectors").properties().forEach(entry -> {
                String hash = entry.getValue().path("metadata").path("contentHash").asString(null);
                if (hash != null) {
                    hashes.put(entry.getKey(), hash);
                }
            });
            return hashes;
        } catch (RestClientResponseException e) {
            throw externalFailure("fetch", e);
        } catch (ResourceAccessException e) {
            throw connectionFailure("fetch", e);
        } catch (RestClientException e) {
            throw responseFailure("fetch", e);
        }
    }

    public Set<String> listRecordIds() {
        Set<String> ids = new LinkedHashSet<>();
        String nextToken = null;

        do {
            URI uri = listUri(nextToken);
            try {
                JsonNode response = restClient.get()
                        .uri(uri)
                        .headers(this::addHeaders)
                        .retrieve()
                        .body(JsonNode.class);

                if (response == null) {
                    break;
                }
                for (JsonNode vector : response.path("vectors")) {
                    String id = vector.path("id").asString();
                    if (!id.isBlank()) {
                        ids.add(id);
                    }
                }
                nextToken = response.path("pagination").path("next").asString(null);
            } catch (RestClientResponseException e) {
                throw externalFailure("list", e);
            } catch (ResourceAccessException e) {
                throw connectionFailure("list", e);
            } catch (RestClientException e) {
                throw responseFailure("list", e);
            }
        } while (nextToken != null && !nextToken.isBlank());

        return ids;
    }

    public void delete(List<String> ids) {
        if (ids.isEmpty()) {
            return;
        }

        try {
            restClient.post()
                    .uri(properties.baseUrl() + "/vectors/delete")
                    .headers(this::addHeaders)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("ids", ids, "namespace", properties.getNamespace()))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException e) {
            throw externalFailure("delete", e);
        } catch (ResourceAccessException e) {
            throw connectionFailure("delete", e);
        }
    }

    private Map<String, Object> toFields(PineconeIndexRecord record) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("_id", record.id());
        fields.put("text", record.text());
        fields.put("jobId", record.jobId());
        fields.put("title", record.title());
        fields.put("company", record.company());
        fields.put("location", record.location());
        putIfPresent(fields, "jobType", record.jobType());
        fields.put("sourceUrl", record.sourceUrl());
        if (record.techStacks() != null && !record.techStacks().isEmpty()) {
            fields.put("techStacks", record.techStacks());
        }
        fields.put("chunkIndex", record.chunkIndex());
        fields.put("chunkCount", record.chunkCount());
        fields.put("contentType", record.contentType());
        fields.put("contentHash", record.contentHash());
        return fields;
    }

    private void putIfPresent(Map<String, Object> fields, String key, String value) {
        if (value != null && !value.isBlank()) {
            fields.put(key, value);
        }
    }

    private URI recordsUri(String operation) {
        return UriComponentsBuilder.fromUriString(properties.baseUrl())
                .pathSegment("records", "namespaces", properties.getNamespace(), operation)
                .build()
                .encode()
                .toUri();
    }

    private URI listUri(String nextToken) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(properties.baseUrl())
                .path("/vectors/list")
                .queryParam("namespace", properties.getNamespace())
                .queryParam("prefix", "job-")
                .queryParam("limit", LIST_PAGE_SIZE);
        if (nextToken != null && !nextToken.isBlank()) {
            builder.queryParam("paginationToken", nextToken);
        }
        return builder.build().encode().toUri();
    }

    private void addHeaders(org.springframework.http.HttpHeaders headers) {
        properties.requireConfigured();
        headers.set("Api-Key", properties.getApiKey());
        headers.set("X-Pinecone-Api-Version", properties.getApiVersion());
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
    }

    private CustomException externalFailure(String operation, RestClientResponseException e) {
        log.warn("[Pinecone] {} 실패: status={}, message={}",
                operation, e.getStatusCode().value(), responseMessage(e));
        return unavailable();
    }

    private String responseMessage(RestClientResponseException e) {
        String responseBody = e.getResponseBodyAsString();
        if (responseBody == null || responseBody.isBlank()) {
            return "empty response";
        }
        try {
            JsonNode error = objectMapper.readTree(responseBody);
            String message = error.path("message").asString();
            if (message.isBlank()) {
                message = error.path("error").path("message").asString();
            }
            if (!message.isBlank()) {
                return message.replaceAll("[\\r\\n]+", " ");
            }
        } catch (JacksonException ignored) {
            // JSON이 아닌 오류 응답은 원문을 로그에 남기지 않는다.
        }
        return "unavailable error detail";
    }

    private CustomException connectionFailure(String operation, ResourceAccessException e) {
        log.warn("[Pinecone] {} 연결 실패: {}", operation, e.getClass().getSimpleName());
        return unavailable();
    }

    private CustomException responseFailure(String operation, RestClientException e) {
        log.warn("[Pinecone] {} 응답 처리 실패: {}", operation, e.getClass().getSimpleName());
        return unavailable();
    }

    private CustomException unavailable() {
        return new CustomException(ErrorCode.CHAT_SERVICE_UNAVAILABLE);
    }
}
