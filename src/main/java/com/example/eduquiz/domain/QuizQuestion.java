package com.example.eduquiz.domain;

import java.util.List;

/**
 * Доменная модель готового вопроса. Не зависит от формата ответа LLM
 * и от DTO HTTP-слоя.
 */
public record QuizQuestion(
        String text,
        List<String> options,
        int correctOptionIndex,
        String explanation
) {
}
