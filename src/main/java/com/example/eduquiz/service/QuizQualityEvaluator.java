package com.example.eduquiz.service;

import com.example.eduquiz.domain.QuizQuestion;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Простая инженерная оценка результата LLM (0..1):
 * покрытие запрошенного количества, уникальность вопросов,
 * полнота структуры (4 варианта + пояснение).
 */
@Component
public class QuizQualityEvaluator {

    public double evaluate(List<QuizQuestion> questions, int requestedCount) {
        if (questions == null || questions.isEmpty() || requestedCount <= 0) {
            return 0.0;
        }

        double coverage = Math.min(1.0, questions.size() / (double) requestedCount);

        Set<String> unique = new HashSet<>();
        int complete = 0;
        for (QuizQuestion question : questions) {
            unique.add(question.text().toLowerCase());
            if (question.options().size() == 4
                    && question.explanation() != null
                    && !question.explanation().isBlank()) {
                complete++;
            }
        }

        double uniqueness = unique.size() / (double) questions.size();
        double completeness = complete / (double) questions.size();

        double score = 0.5 * coverage + 0.25 * uniqueness + 0.25 * completeness;
        return Math.round(score * 100.0) / 100.0;
    }
}
