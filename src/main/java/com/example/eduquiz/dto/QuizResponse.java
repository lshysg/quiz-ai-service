package com.example.eduquiz.dto;

import com.example.eduquiz.domain.GeneratedQuiz;

import java.util.List;

/** Ответ API: тест, провайдер и оценка качества генерации. */
public record QuizResponse(
        String topic,
        String provider,
        double qualityScore,
        List<QuestionDto> questions
) {
    public static QuizResponse from(GeneratedQuiz quiz) {
        return new QuizResponse(
                quiz.topic(),
                quiz.provider(),
                quiz.qualityScore(),
                quiz.questions().stream().map(QuestionDto::from).toList()
        );
    }
}
