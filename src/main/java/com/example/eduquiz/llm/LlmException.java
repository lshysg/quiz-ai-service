package com.example.eduquiz.llm;

/** Ошибка LLM-слоя (сеть, таймаут, некорректный ответ провайдера). */
public class LlmException extends RuntimeException {

    public LlmException(String message) {
        super(message);
    }

    public LlmException(String message, Throwable cause) {
        super(message, cause);
    }
}
