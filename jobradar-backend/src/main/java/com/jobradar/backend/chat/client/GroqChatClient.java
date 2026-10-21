package com.jobradar.backend.chat.client;

import com.jobradar.backend.global.config.LocalEnvReader;
import com.jobradar.backend.global.exception.CustomException;
import com.jobradar.backend.global.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;

@Slf4j
@Component
public class GroqChatClient {

    private final RestClient restClient;
    private final String apiKey;
    private final String apiUrl;
    private final String model;

    public GroqChatClient(
            RestClient.Builder restClientBuilder,
            @Value("${ai.api-key:${GROQ_API_KEY:${AI_API_KEY:}}}") String apiKey,
            @Value("${ai.base-url:${AI_BASE_URL:https://api.groq.com/openai/v1/chat/completions}}") String apiUrl,
            @Value("${ai.model:${AI_MODEL:openai/gpt-oss-120b}}") String model,
            LocalEnvReader localEnvReader
    ) {
        this.restClient = restClientBuilder.build();
        this.apiKey = localEnvReader.firstNonBlank(apiKey, "GROQ_API_KEY");
        this.apiUrl = apiUrl;
        this.model = model;
    }

    public String complete(String systemPrompt, String userPrompt) {
        if (apiKey == null || apiKey.isBlank()) {
            log.warn("[Groq Chat] API key가 설정되지 않았습니다.");
            throw unavailable();
        }

        Map<String, Object> body = Map.of(
                "model", model,
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userPrompt)
                ),
                "temperature", 0.1,
                "max_tokens", 700
        );

        try {
            JsonNode response = restClient.post()
                    .uri(apiUrl)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("Authorization", "Bearer " + apiKey)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);

            String answer = response == null
                    ? null
                    : response.path("choices").path(0).path("message").path("content").asString(null);
            if (answer == null || answer.isBlank()) {
                log.warn("[Groq Chat] 비어 있는 응답을 받았습니다. model={}", model);
                throw unavailable();
            }
            return answer.strip();
        } catch (RestClientResponseException e) {
            log.warn("[Groq Chat] API 호출 실패: status={}, model={}",
                    e.getStatusCode().value(), model);
            throw unavailable();
        } catch (ResourceAccessException e) {
            log.warn("[Groq Chat] 연결 실패: {}", e.getClass().getSimpleName());
            throw unavailable();
        } catch (RestClientException e) {
            log.warn("[Groq Chat] 응답 처리 실패: {}", e.getClass().getSimpleName());
            throw unavailable();
        }
    }

    private CustomException unavailable() {
        return new CustomException(ErrorCode.CHAT_SERVICE_UNAVAILABLE);
    }
}
