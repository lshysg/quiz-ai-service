package com.example.eduquiz.dto;

import com.example.eduquiz.domain.QuizQuestion;

import java.util.List;

/** Вопрос теста в API-контракте. */
public record QuestionDto(
        String question,
        List<String> options,
        int correctOptionIndex,
        String explanation
) {
    public static QuestionDto from(QuizQuestion question) {
        return new QuestionDto(
                question.text(),
                question.options(),
                question.correctOptionIndex(),
                question.explanation()
        );
    }
}
