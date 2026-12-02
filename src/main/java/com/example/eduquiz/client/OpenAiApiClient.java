package com.example.eduquiz.client;

import com.example.eduquiz.config.LlmProperties;
import com.example.eduquiz.llm.LlmException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * HTTP-клиент OpenAI-совместимого Chat Completions API.
 * Содержит только транспорт: никакой бизнес-логики и знания о квизах.
 */
@Component
public class OpenAiApiClient {

    private static final Logger log = LoggerFactory.getLogger(OpenAiApiClient.class);

    private final RestClient restClient;
    private final LlmProperties properties;
    private final ObjectMapper objectMapper;

    public OpenAiApiClient(RestClient.Builder builder,
                           LlmProperties properties,
                           ObjectMapper objectMapper) {
        LlmProperties.Provider provider = properties.provider("openai");
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        int timeoutMs = (int) provider.getTimeout().toMillis();
        factory.setConnectTimeout(timeoutMs);
        factory.setReadTimeout(timeoutMs);

        this.restClient = builder
                .baseUrl(provider.getBaseUrl())
                .requestFactory(factory)
                .build();
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    /**
     * @return текст ответа модели
     */
    public String chat(String systemPrompt, String userPrompt) {
        LlmProperties.Provider provider = properties.provider("openai");
        if (provider.getApiKey() == null || provider.getApiKey().isBlank()) {
            throw new LlmException("OpenAI API key is not configured");
        }
        if (provider.getBaseUrl() == null || provider.getBaseUrl().isBlank()) {
            throw new LlmException("OpenAI base URL is not configured");
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", provider.getModel());
        payload.put("messages", List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", userPrompt)
        ));
        payload.put("temperature", 0.4);
        payload.put("max_tokens", 1200);

        try {
            String body = restClient.post()
                    .uri("/chat/completions")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + provider.getApiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(String.class);

            JsonNode content = objectMapper.readTree(body)
                    .path("choices").path(0).path("message").path("content");
            if (content.isMissingNode() || content.asText().isBlank()) {
                throw new LlmException("Empty completion from OpenAI");
            }
            return content.asText();
        } catch (LlmException e) {
            throw e;
        } catch (Exception e) {
            // В лог не попадает ни промпт, ни ответ, ни ключ.
            log.warn("openai.request.failed: {}", e.getClass().getSimpleName());
            throw new LlmException("OpenAI request failed: " + e.getClass().getSimpleName(), e);
        }
    }
}
