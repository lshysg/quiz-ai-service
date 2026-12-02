package com.example.eduquiz.service;

/** Некорректный запрос на генерацию теста (HTTP 400). */
public class InvalidQuizRequestException extends RuntimeException {

    public InvalidQuizRequestException(String message) {
        super(message);
    }
}
