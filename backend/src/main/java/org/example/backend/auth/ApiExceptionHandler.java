package org.example.backend.auth;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

/** Every error becomes {"message": "..."} so the frontend can show it directly. */
@RestControllerAdvice
public class ApiExceptionHandler {

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<Map<String, String>> validation(MethodArgumentNotValidException e) {
		String message = e.getBindingResult().getFieldErrors().stream()
				.findFirst()
				.map(f -> f.getDefaultMessage())
				.orElse("Invalid request");
		return ResponseEntity.badRequest().body(Map.of("message", message));
	}

	@ExceptionHandler(ResponseStatusException.class)
	public ResponseEntity<Map<String, String>> status(ResponseStatusException e) {
		String message = e.getReason() == null ? "Request failed" : e.getReason();
		return ResponseEntity.status(e.getStatusCode()).body(Map.of("message", message));
	}

	/** A database constraint was violated, e.g. a duplicate email or SKU. */
	@ExceptionHandler(DataIntegrityViolationException.class)
	public ResponseEntity<Map<String, String>> conflict(DataIntegrityViolationException e) {
		String detail = String.valueOf(e.getMostSpecificCause().getMessage()).toLowerCase();
		String message = detail.contains("email") ? "Email is already registered"
				: detail.contains("duplicate key") ? "A record with the same value already exists"
				: "The data breaks a database rule";
		return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", message));
	}
}
