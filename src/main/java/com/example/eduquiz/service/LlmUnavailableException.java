package com.example.eduquiz.service;

/** LLM недоступна, fallback не дал результата (HTTP 503). */
public class LlmUnavailableException extends RuntimeException {

    public LlmUnavailableException(String message) {
        super(message);
    }
}
