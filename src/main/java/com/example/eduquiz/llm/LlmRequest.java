package com.example.eduquiz.llm;

import java.util.Map;

/**
 * Провайдеро-независимый запрос к LLM.
 * attributes — необязательные подсказки (тема, количество вопросов), которые
 * нужны локальной модели-заглушке; внешний провайдер их игнорирует.
 */
public record LlmRequest(
        String systemPrompt,
        String prompt,
        int maxTokens,
        double temperature,
        Map<String, String> attributes
) {
    public LlmRequest {
        attributes = attributes == null ? Map.of() : Map.copyOf(attributes);
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private String systemPrompt = "";
        private String prompt = "";
        private int maxTokens = 800;
        private double temperature = 0.5;
        private Map<String, String> attributes = Map.of();

        public Builder systemPrompt(String value) {
            this.systemPrompt = value;
            return this;
        }

        public Builder prompt(String value) {
            this.prompt = value;
            return this;
        }

        public Builder maxTokens(int value) {
            this.maxTokens = value;
            return this;
        }

        public Builder temperature(double value) {
            this.temperature = value;
            return this;
        }

        public Builder attributes(Map<String, String> value) {
            this.attributes = value;
            return this;
        }

        public LlmRequest build() {
            return new LlmRequest(systemPrompt, prompt, maxTokens, temperature, attributes);
        }
    }
}
