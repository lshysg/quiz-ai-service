package com.example.eduquiz.llm;

/** Ответ LLM: текст, имя провайдера, признак fallback и задержка. */
public record LlmResponse(
        String text,
        String provider,
        boolean fallback,
        long latencyMs
) {
    public static LlmResponse fallback(String text) {
        return new LlmResponse(text, "none", true, 0);
    }
}
