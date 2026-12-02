package com.example.eduquiz.service;

import com.example.eduquiz.domain.QuizQuestion;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class QuizQualityEvaluatorTest {

    private final QuizQualityEvaluator evaluator = new QuizQualityEvaluator();

    @Test
    void givesMaximumScoreForCompleteUniqueQuiz() {
        List<QuizQuestion> questions = List.of(question("Вопрос 1"), question("Вопрос 2"));

        double score = evaluator.evaluate(questions, 2);

        assertThat(score).isEqualTo(1.0);
    }

    @Test
    void penalizesIncompleteCoverage() {
        double score = evaluator.evaluate(List.of(question("Вопрос 1")), 4);

        assertThat(score).isLessThan(1.0);
        assertThat(score).isGreaterThan(0.0);
    }

    @Test
    void returnsZeroForEmptyResult() {
        assertThat(evaluator.evaluate(List.of(), 5)).isZero();
    }

    private static QuizQuestion question(String text) {
        return new QuizQuestion(text, List.of("A", "B", "C", "D"), 0, "пояснение");
    }
}
