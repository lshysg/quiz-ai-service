package com.example.eduquiz.llm;

import com.example.eduquiz.config.LlmProperties;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Единая точка входа к LLM. Инкапсулирует:
 * выбор провайдера по конфигурации, retries с backoff, fallback,
 * метрики и логирование без раскрытия содержимого промпта.
 */
@Component
public class AiGateway {

    private static final Logger log = LoggerFactory.getLogger(AiGateway.class);

    private final Map<String, LlmClient> clients;
    private final LlmProperties properties;
    private final MeterRegistry meterRegistry;

    public AiGateway(List<LlmClient> clients,
                     LlmProperties properties,
                     MeterRegistry meterRegistry) {
        this.clients = clients.stream()
                .collect(Collectors.toMap(LlmClient::providerName, Function.identity()));
        this.properties = properties;
        this.meterRegistry = meterRegistry;
    }

    public LlmResponse generate(LlmRequest request) {
        String activeProvider = properties.getActiveProvider();
        try {
            return callWithRetries(activeProvider, request);
        } catch (Exception primaryError) {
            log.warn("llm.provider.failed provider={} reason={}",
                    activeProvider, primaryError.getClass().getSimpleName());
            return fallback(activeProvider, request, primaryError);
        }
    }

    private LlmResponse fallback(String failedProvider, LlmRequest request, Exception cause) {
        String fallbackProvider = properties.getFallbackProvider();
        boolean fallbackAvailable = fallbackProvider != null
                && !fallbackProvider.isBlank()
                && !fallbackProvider.equals(failedProvider)
                && clients.containsKey(fallbackProvider);

        if (!fallbackAvailable) {
            meterRegistry.counter("llm.requests", "provider", failedProvider, "status", "fallback_failed")
                    .increment();
            log.error("llm.fallback.unavailable provider={} reason={}",
                    failedProvider, cause.getClass().getSimpleName());
            return LlmResponse.fallback("Сервис генерации временно недоступен. Попробуйте позже.");
        }

        try {
            LlmResponse response = callWithRetries(fallbackProvider, request);
            log.info("llm.fallback.used provider={} latencyMs={}",
                    fallbackProvider, response.latencyMs());
            return new LlmResponse(response.text(), fallbackProvider, true, response.latencyMs());
        } catch (Exception fallbackError) {
            meterRegistry.counter("llm.requests", "provider", fallbackProvider, "status", "fallback_failed")
                    .increment();
            log.error("llm.fallback.failed provider={} reason={}",
                    fallbackProvider, fallbackError.getClass().getSimpleName());
            return LlmResponse.fallback("Сервис генерации временно недоступен. Попробуйте позже.");
        }
    }

    private LlmResponse callWithRetries(String providerName, LlmRequest request) {
        LlmClient client = clients.get(providerName);
        if (client == null) {
            throw new LlmException("Unknown LLM provider: " + providerName);
        }

        int maxRetries = Math.max(0, properties.provider(providerName).getMaxRetries());
        LlmException lastError = null;

        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            long startedAt = System.currentTimeMillis();
            try {
                LlmResponse response = client.generate(request);
                long latency = System.currentTimeMillis() - startedAt;
                meterRegistry.counter("llm.requests",
                                "provider", providerName, "status", "success")
                        .increment();
                meterRegistry.timer("llm.latency", "provider", providerName)
                        .record(java.time.Duration.ofMillis(latency));
                log.info("llm.request provider={} attempt={} promptChars={} latencyMs={}",
                        providerName, attempt + 1, request.prompt().length(), latency);
                return response;
            } catch (Exception e) {
                lastError = new LlmException("LLM call failed for provider " + providerName, e);
                meterRegistry.counter("llm.requests",
                                "provider", providerName, "status", "error")
                        .increment();
                log.warn("llm.request.error provider={} attempt={} reason={}",
                        providerName, attempt + 1, e.getClass().getSimpleName());
                if (attempt < maxRetries) {
                    sleepBeforeRetry(attempt + 1);
                }
            }
        }
        throw lastError != null ? lastError : new LlmException("LLM call failed");
    }

    private void sleepBeforeRetry(int attempt) {
        long backoff = properties.getRetryBackoff().toMillis() * attempt;
        if (backoff <= 0) {
            return;
        }
        try {
            Thread.sleep(backoff);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException("Retry interrupted", e);
        }
    }
}
