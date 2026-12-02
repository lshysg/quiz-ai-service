package com.example.eduquiz.controller;

import com.example.eduquiz.dto.ErrorResponse;
import com.example.eduquiz.service.InvalidLlmOutputException;
import com.example.eduquiz.service.InvalidQuizRequestException;
import com.example.eduquiz.service.LlmUnavailableException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.stream.Collectors;

/** Преобразование исключений в единый формат ошибок API. */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(InvalidQuizRequestException.class)
    public ResponseEntity<ErrorResponse> handleInvalidRequest(InvalidQuizRequestException e) {
        return error(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return error(HttpStatus.BAD_REQUEST, message);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableBody(HttpMessageNotReadableException e) {
        return error(HttpStatus.BAD_REQUEST, "request body is missing or is not valid JSON (check UTF-8 encoding)");
    }

    @ExceptionHandler(InvalidLlmOutputException.class)
    public ResponseEntity<ErrorResponse> handleInvalidLlmOutput(InvalidLlmOutputException e) {
        return error(HttpStatus.BAD_GATEWAY, e.getMessage());
    }

    @ExceptionHandler(LlmUnavailableException.class)
    public ResponseEntity<ErrorResponse> handleUnavailable(LlmUnavailableException e) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
    }

    private ResponseEntity<ErrorResponse> error(HttpStatus status, String message) {
        return ResponseEntity.status(status)
                .body(new ErrorResponse(Instant.now(), status.value(), status.getReasonPhrase(), message));
    }
}
