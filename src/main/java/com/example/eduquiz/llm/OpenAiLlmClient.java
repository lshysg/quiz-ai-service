package com.example.eduquiz.llm;

import com.example.eduquiz.client.OpenAiApiClient;
import org.springframework.stereotype.Component;

/** LlmClient поверх внешнего OpenAI-совместимого API. */
@Component
public class OpenAiLlmClient implements LlmClient {

    public static final String PROVIDER_NAME = "openai";

    private final OpenAiApiClient apiClient;

    public OpenAiLlmClient(OpenAiApiClient apiClient) {
        this.apiClient = apiClient;
    }

    @Override
    public String providerName() {
        return PROVIDER_NAME;
    }

    @Override
    public LlmResponse generate(LlmRequest request) {
        long startedAt = System.currentTimeMillis();
        String text = apiClient.chat(request.systemPrompt(), request.prompt());
        return new LlmResponse(
                text,
                PROVIDER_NAME,
                false,
                System.currentTimeMillis() - startedAt
        );
    }
}
