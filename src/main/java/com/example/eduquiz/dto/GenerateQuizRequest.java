package com.example.eduquiz.dto;

import com.example.eduquiz.domain.Difficulty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Запрос на генерацию теста.
 *
 * @param material   учебный материал (текст лекции/параграфа)
 * @param topic      тема теста
 * @param count      количество вопросов (1..20)
 * @param difficulty сложность
 */
public record GenerateQuizRequest(

        @NotBlank(message = "material is required")
        @Size(min = 50, max = 20000, message = "material length must be between 50 and 20000 characters")
        String material,

        @NotBlank(message = "topic is required")
        @Size(max = 200, message = "topic must be at most 200 characters")
        String topic,

        @NotNull(message = "count is required")
        @Min(value = 1, message = "count must be at least 1")
        @Max(value = 20, message = "count must be at most 20")
        Integer count,

        @NotNull(message = "difficulty is required")
        Difficulty difficulty
) {
}
