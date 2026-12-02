package com.example.eduquiz.service;

/** Модель вернула ответ, не прошедший guardrails (HTTP 502). */
public class InvalidLlmOutputException extends RuntimeException {

    public InvalidLlmOutputException(String message) {
        super(message);
    }
}
