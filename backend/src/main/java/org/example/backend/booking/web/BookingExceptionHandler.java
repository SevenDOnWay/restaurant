package org.example.backend.booking.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;

@RestControllerAdvice(assignableTypes = BookingController.class)
public class BookingExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException exception) {
        Map<String, String> errors = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors().forEach(error ->
                errors.putIfAbsent(error.getField(), error.getDefaultMessage())
        );
        return ResponseEntity.badRequest().body(
                new ApiError(OffsetDateTime.now(ZoneOffset.UTC), 400,
                        "Please check the booking information.", errors)
        );
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiError> handleBadRequest(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().body(
                new ApiError(OffsetDateTime.now(ZoneOffset.UTC), 400,
                        exception.getMessage(), Map.of())
        );
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ApiError> handleConflictOrState(IllegalStateException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(
                new ApiError(OffsetDateTime.now(ZoneOffset.UTC), 409,
                        exception.getMessage(), Map.of())
        );
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiError> handleResponseStatus(ResponseStatusException exception) {
        int statusCode = exception.getStatusCode().value();
        return ResponseEntity.status(exception.getStatusCode()).body(
                new ApiError(OffsetDateTime.now(ZoneOffset.UTC), statusCode,
                        exception.getReason() != null ? exception.getReason() : exception.getMessage(), Map.of())
        );
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<ApiError> handleNotFound(NoSuchElementException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(
                new ApiError(OffsetDateTime.now(ZoneOffset.UTC), 404,
                        exception.getMessage(), Map.of())
        );
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadableBody(HttpMessageNotReadableException exception) {
        return ResponseEntity.badRequest().body(
                new ApiError(OffsetDateTime.now(ZoneOffset.UTC), 400,
                        "Invalid request body. Check the date, time, and JSON format.", Map.of())
        );
    }

    public record ApiError(
            OffsetDateTime timestamp,
            int status,
            String message,
            Map<String, String> errors
    ) { }
}
