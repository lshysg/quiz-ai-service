package com.example.eduquiz.domain;

import java.util.List;

/**
 * Результат генерации: вопросы, фактически использованный провайдер
 * и оценка качества ответа модели (0..1).
 */
public record GeneratedQuiz(
        String topic,
        String provider,
        double qualityScore,
        List<QuizQuestion> questions
) {
}
