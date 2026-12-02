package com.example.eduquiz.controller;

import com.example.eduquiz.dto.GenerateQuizRequest;
import com.example.eduquiz.dto.QuizResponse;
import com.example.eduquiz.service.QuizGenerationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * HTTP-слой. Не содержит бизнес-логики и не вызывает LLM/внешние API.
 * Вся работа делегируется service-layer.
 */
@RestController
@RequestMapping("/api/v1/quizzes")
public class QuizController {

    private final QuizGenerationService quizGenerationService;

    public QuizController(QuizGenerationService quizGenerationService) {
        this.quizGenerationService = quizGenerationService;
    }

    @PostMapping("/generate")
    public ResponseEntity<QuizResponse> generate(@Valid @RequestBody GenerateQuizRequest request) {
        return ResponseEntity.ok(QuizResponse.from(quizGenerationService.generate(request)));
    }
}
