package com.example.eduquiz.llm;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Внутренняя модель / заглушка. Работает без сети и без ключей,
 * возвращает детерминированный JSON в том же контракте, что и OpenAI.
 * Используется как fallback и для локальной разработки.
 */
@Component
public class InternalLlmClient implements LlmClient {

    public static final String PROVIDER_NAME = "internal";

    private final ObjectMapper objectMapper;

    public InternalLlmClient(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String providerName() {
        return PROVIDER_NAME;
    }

    @Override
    public LlmResponse generate(LlmRequest request) {
        long startedAt = System.currentTimeMillis();

        int count = parseInt(request.attributes().get("count"), 3);
        String topic = request.attributes().getOrDefault("topic", "учебный материал");
        String material = request.attributes().getOrDefault("material", request.prompt());
        List<String> facts = splitIntoSentences(material);

        List<Map<String, Object>> questions = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String fact = facts.isEmpty()
                    ? "Материал по теме «" + topic + "»"
                    : facts.get(i % facts.size());

            List<String> options = List.of(
                    shorten(fact, 180),
                    "Данное утверждение не относится к теме",
                    "В материале это не рассматривается",
                    "Все перечисленные варианты неверны"
            );

            Map<String, Object> question = new LinkedHashMap<>();
            question.put("question", "Вопрос " + (i + 1) + " по теме «" + topic + "»: какое утверждение верно?");
            question.put("options", options);
            question.put("correctOptionIndex", 0);
            question.put("explanation", shorten(fact, 300));
            questions.add(question);
        }

        try {
            String json = objectMapper.writeValueAsString(Map.of("questions", questions));
            return new LlmResponse(json, PROVIDER_NAME, false,
                    System.currentTimeMillis() - startedAt);
        } catch (Exception e) {
            throw new LlmException("Internal LLM failed to build response", e);
        }
    }

    private static List<String> splitIntoSentences(String text) {
        List<String> result = new ArrayList<>();
        for (String part : text.split("(?<=[.!?])\\s+")) {
            String sentence = part.strip();
            if (sentence.length() > 20) {
                result.add(sentence);
            }
        }
        return result;
    }

    private static String shorten(String text, int max) {
        if (text == null) {
            return "";
        }
        String normalized = text.strip();
        return normalized.length() <= max ? normalized : normalized.substring(0, max - 1) + "…";
    }

    private static int parseInt(String value, int defaultValue) {
        try {
            return value == null ? defaultValue : Math.max(1, Integer.parseInt(value));
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
