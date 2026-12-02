package com.example.eduquiz.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Настройки LLM-слоя. Секреты приходят только из переменных окружения
 * (см. application.yml: ${OPENAI_API_KEY}), в репозитории их нет.
 */
@ConfigurationProperties(prefix = "llm")
public class LlmProperties {

    /** Провайдер, который используется по умолчанию. */
    private String activeProvider = "internal";

    /** Провайдер, к которому выполняется fallback при отказе основного. */
    private String fallbackProvider = "internal";

    /** Сколько повторов делать после первой неудачной попытки. */
    private int maxRetries = 2;

    /** Базовая пауза между повторами (умножается на номер попытки). */
    private Duration retryBackoff = Duration.ofMillis(300);

    private Map<String, Provider> providers = new LinkedHashMap<>();

    public String getActiveProvider() {
        return activeProvider;
    }

    public void setActiveProvider(String activeProvider) {
        this.activeProvider = activeProvider;
    }

    public String getFallbackProvider() {
        return fallbackProvider;
    }

    public void setFallbackProvider(String fallbackProvider) {
        this.fallbackProvider = fallbackProvider;
    }

    public int getMaxRetries() {
        return maxRetries;
    }

    public void setMaxRetries(int maxRetries) {
        this.maxRetries = maxRetries;
    }

    public Duration getRetryBackoff() {
        return retryBackoff;
    }

    public void setRetryBackoff(Duration retryBackoff) {
        this.retryBackoff = retryBackoff;
    }

    public Map<String, Provider> getProviders() {
        return providers;
    }

    public void setProviders(Map<String, Provider> providers) {
        this.providers = providers;
    }

    public Provider provider(String name) {
        Provider provider = providers.get(name);
        return provider != null ? provider : new Provider();
    }

    public static class Provider {
        private String baseUrl = "";
        private String apiKey = "";
        private String model = "";
        private Duration timeout = Duration.ofSeconds(8);
        private int maxRetries = 2;

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }

        public Duration getTimeout() {
            return timeout;
        }

        public void setTimeout(Duration timeout) {
            this.timeout = timeout;
        }

        public int getMaxRetries() {
            return maxRetries;
        }

        public void setMaxRetries(int maxRetries) {
            this.maxRetries = maxRetries;
        }
    }
}
