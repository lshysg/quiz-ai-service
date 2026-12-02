package com.example.eduquiz.llm;

import com.example.eduquiz.config.LlmProperties;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class AiGatewayTest {

    private LlmProperties properties;
    private SimpleMeterRegistry meterRegistry;

    @BeforeEach
    void setUp() {
        properties = new LlmProperties();
        properties.setActiveProvider("openai");
        properties.setFallbackProvider("internal");
        properties.setRetryBackoff(Duration.ZERO);

        Map<String, LlmProperties.Provider> providers = new LinkedHashMap<>();
        LlmProperties.Provider openAi = new LlmProperties.Provider();
        openAi.setMaxRetries(2);
        providers.put("openai", openAi);
        LlmProperties.Provider internal = new LlmProperties.Provider();
        internal.setMaxRetries(0);
        providers.put("internal", internal);
        properties.setProviders(providers);

        meterRegistry = new SimpleMeterRegistry();
    }

    @Test
    @DisplayName("повторяет вызов при ошибке провайдера и возвращает успешный ответ")
    void retriesBeforeGivingUp() {
        AtomicInteger calls = new AtomicInteger();
        LlmClient flaky = client("openai", () -> {
            if (calls.incrementAndGet() < 2) {
                throw new LlmException("timeout");
            }
            return "{\"questions\":[]}";
        });

        AiGateway gateway = new AiGateway(List.of(flaky), properties, meterRegistry);

        LlmResponse response = gateway.generate(request());

        assertThat(response.text()).contains("questions");
        assertThat(calls.get()).isEqualTo(2);
        assertThat(meterRegistry.counter("llm.requests",
                "provider", "openai", "status", "success").count()).isEqualTo(1.0);
    }

    @Test
    @DisplayName("переключается на fallback-провайдера после исчерпания retries")
    void fallsBackToSecondaryProvider() {
        AtomicInteger primaryCalls = new AtomicInteger();
        LlmClient failing = client("openai", () -> {
            primaryCalls.incrementAndGet();
            throw new LlmException("provider is down");
        });
        LlmClient internal = client("internal", () -> "{\"questions\":[]}");

        AiGateway gateway = new AiGateway(List.of(failing, internal), properties, meterRegistry);

        LlmResponse response = gateway.generate(request());

        assertThat(response.provider()).isEqualTo("internal");
        assertThat(response.fallback()).isTrue();
        // 1 попытка + 2 retry по конфигурации
        assertThat(primaryCalls.get()).isEqualTo(3);
    }

    @Test
    @DisplayName("возвращает безопасный fallback-ответ, если недоступны все провайдеры")
    void returnsSafeResponseWhenAllProvidersFail() {
        LlmClient failing = client("openai", () -> {
            throw new LlmException("down");
        });

        AiGateway gateway = new AiGateway(List.of(failing), properties, meterRegistry);

        LlmResponse response = gateway.generate(request());

        assertThat(response.fallback()).isTrue();
        assertThat(response.provider()).isEqualTo("none");
        assertThat(response.text()).contains("недоступен");
    }

    private static LlmRequest request() {
        return LlmRequest.builder()
                .systemPrompt("system")
                .prompt("prompt")
                .attributes(Map.of("topic", "Java", "count", "3", "material", "material"))
                .build();
    }

    private static LlmClient client(String name, java.util.function.Supplier<String> supplier) {
        return new LlmClient() {
            @Override
            public String providerName() {
                return name;
            }

            @Override
            public LlmResponse generate(LlmRequest request) {
                return new LlmResponse(supplier.get(), name, false, 1);
            }
        };
    }
}
