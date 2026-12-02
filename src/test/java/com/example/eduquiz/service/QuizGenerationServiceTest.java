package com.example.eduquiz.service;

import com.example.eduquiz.domain.Difficulty;
import com.example.eduquiz.domain.GeneratedQuiz;
import com.example.eduquiz.dto.GenerateQuizRequest;
import com.example.eduquiz.llm.AiGateway;
import com.example.eduquiz.llm.LlmRequest;
import com.example.eduquiz.llm.LlmResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QuizGenerationServiceTest {

    private static final String MATERIAL = """
            Java — объектно-ориентированный язык программирования. JVM исполняет байт-код
            и обеспечивает кроссплатформенность. Spring Boot упрощает конфигурацию приложений
            и предоставляет встроенный сервер. REST-контроллер обрабатывает HTTP-запросы.
            """;

    @Mock
    private AiGateway aiGateway;

    private QuizGenerationService service;

    @BeforeEach
    void setUp() {
        service = new QuizGenerationService(
                aiGateway,
                new ObjectMapper(),
                new QuizQualityEvaluator()
        );
    }

    @Test
    @DisplayName("возвращает доменный тест и провайдера из ответа LLM")
    void generatesQuizFromValidLlmResponse() {
        when(aiGateway.generate(any())).thenReturn(
                new LlmResponse(validJson(2), "openai", false, 120));

        GeneratedQuiz quiz = service.generate(request(2));

        assertThat(quiz.topic()).isEqualTo("Java и Spring Boot");
        assertThat(quiz.provider()).isEqualTo("openai");
        assertThat(quiz.questions()).hasSize(2);
        assertThat(quiz.questions().getFirst().options()).hasSize(4);
        assertThat(quiz.qualityScore()).isGreaterThan(0.0);
    }

    @Test
    @DisplayName("убирает markdown-обёртку ```json вокруг ответа модели")
    void acceptsMarkdownFencedJson() {
        when(aiGateway.generate(any())).thenReturn(
                new LlmResponse("```json\n" + validJson(1) + "\n```", "openai", false, 50));

        GeneratedQuiz quiz = service.generate(request(1));

        assertThat(quiz.questions()).hasSize(1);
    }

    @Test
    @DisplayName("отбрасывает вопросы, нарушившие guardrails (не 4 варианта)")
    void rejectsQuestionsWithInvalidOptions() {
        String json = """
                {"questions":[
                  {"question":"Некорректный вопрос","options":["A","B"],
                   "correctOptionIndex":0,"explanation":"..."},
                  {"question":"Корректный вопрос","options":["A","B","C","D"],
                   "correctOptionIndex":1,"explanation":"пояснение"}
                ]}
                """;
        when(aiGateway.generate(any())).thenReturn(new LlmResponse(json, "openai", false, 40));

        GeneratedQuiz quiz = service.generate(request(2));

        assertThat(quiz.questions()).hasSize(1);
        assertThat(quiz.questions().getFirst().text()).isEqualTo("Корректный вопрос");
        assertThat(quiz.qualityScore()).isLessThan(1.0);
    }

    @Test
    @DisplayName("бросает InvalidLlmOutputException, если валидных вопросов нет")
    void failsWhenNoQuestionsPassGuardrails() {
        when(aiGateway.generate(any())).thenReturn(
                new LlmResponse("{\"questions\":[]}", "openai", false, 30));

        assertThatThrownBy(() -> service.generate(request(2)))
                .isInstanceOf(InvalidLlmOutputException.class)
                .hasMessageContaining("no valid questions");
    }

    @Test
    @DisplayName("бросает LlmUnavailableException при fallback-ответе gateway")
    void failsWhenGatewayReturnsFallback() {
        when(aiGateway.generate(any())).thenReturn(LlmResponse.fallback("Сервис недоступен"));

        assertThatThrownBy(() -> service.generate(request(2)))
                .isInstanceOf(LlmUnavailableException.class);
    }

    @Test
    @DisplayName("отклоняет слишком короткий учебный материал без обращения к LLM")
    void rejectsTooShortMaterial() {
        GenerateQuizRequest invalid = new GenerateQuizRequest(
                "коротко", "Java", 3, Difficulty.EASY);

        assertThatThrownBy(() -> service.generate(invalid))
                .isInstanceOf(InvalidQuizRequestException.class)
                .hasMessageContaining("at least 50");

        verify(aiGateway, never()).generate(any());
    }

    @Test
    @DisplayName("отклоняет count вне диапазона 1..20")
    void rejectsInvalidQuestionCount() {
        GenerateQuizRequest invalid = new GenerateQuizRequest(
                MATERIAL, "Java", 50, Difficulty.EASY);

        assertThatThrownBy(() -> service.generate(invalid))
                .isInstanceOf(InvalidQuizRequestException.class)
                .hasMessageContaining("count must be between");
    }

    @Test
    @DisplayName("передаёт в LLM контекст проекта: материал, тему, сложность и требования")
    void buildsPromptWithProjectContext() {
        when(aiGateway.generate(any())).thenReturn(
                new LlmResponse(validJson(1), "internal", false, 10));

        service.generate(request(1));

        ArgumentCaptor<LlmRequest> captor = ArgumentCaptor.forClass(LlmRequest.class);
        verify(aiGateway).generate(captor.capture());
        LlmRequest llmRequest = captor.getValue();

        assertThat(llmRequest.prompt())
                .contains("Java — объектно-ориентированный язык")
                .contains("Тема: Java и Spring Boot")
                .contains("Сложность: MEDIUM")
                .contains("ровно 4 вариантов ответа");
        assertThat(llmRequest.systemPrompt()).contains("только JSON");
        assertThat(llmRequest.attributes()).containsEntry("count", "1");
    }

    private static GenerateQuizRequest request(int count) {
        return new GenerateQuizRequest(MATERIAL, "Java и Spring Boot", count, Difficulty.MEDIUM);
    }

    private static String validJson(int count) {
        StringBuilder questions = new StringBuilder();
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                questions.append(',');
            }
            questions.append("""
                    {"question":"Вопрос %d по Java",
                     "options":["JVM исполняет байт-код","JVM — это IDE","JVM — это БД","JVM — это HTTP-сервер"],
                     "correctOptionIndex":0,
                     "explanation":"JVM исполняет байт-код."}
                    """.formatted(i + 1));
        }
        return "{\"questions\":[" + questions + "]}";
    }
}
