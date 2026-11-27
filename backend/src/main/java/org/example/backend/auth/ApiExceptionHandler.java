package org.example.backend.auth;

import jakarta.servlet.http.HttpServletRequest;
import org.example.backend.AppErrorController;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/** Returns unified {code, message, fieldErrors, path, timestamp} JSON for API errors. */
@RestControllerAdvice
public class ApiExceptionHandler {

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<Map<String, Object>> validation(MethodArgumentNotValidException e, HttpServletRequest req) {
		Map<String, String> fieldErrors = new LinkedHashMap<>();
		e.getBindingResult().getFieldErrors().forEach(f ->
				fieldErrors.putIfAbsent(f.getField(), f.getDefaultMessage() != null ? f.getDefaultMessage() : "Invalid value")
		);
		String message = fieldErrors.values().stream().findFirst().orElse("Invalid request");
		return ResponseEntity.badRequest().body(
				AppErrorController.buildErrorJson(
						HttpStatus.BAD_REQUEST.value(),
						"VALIDATION_ERROR",
						message,
						fieldErrors,
						req.getRequestURI()
				)
		);
	}

	@ExceptionHandler(ResponseStatusException.class)
	public ResponseEntity<Map<String, Object>> status(ResponseStatusException e, HttpServletRequest req) {
		int statusCode = e.getStatusCode().value();
		String message = e.getReason() == null ? "Request failed" : e.getReason();
		HttpStatus resolved = HttpStatus.resolve(statusCode);
		String code = resolved != null ? resolved.name() : "ERROR_" + statusCode;
		Map<String, String> fieldErrors = (statusCode == HttpStatus.CONFLICT.value()
				&& req.getRequestURI().startsWith("/api/auth/register")
				&& message.toLowerCase().contains("email"))
				? Map.of("email", message)
				: Map.of();
		return ResponseEntity.status(e.getStatusCode()).body(
				AppErrorController.buildErrorJson(statusCode, code, message, fieldErrors, req.getRequestURI())
		);
	}

	/** Map PostgreSQL unique (23505) and FK (23503) violations to clean 409 Conflict. */
	@ExceptionHandler(DataIntegrityViolationException.class)
	public ResponseEntity<Map<String, Object>> conflict(DataIntegrityViolationException e, HttpServletRequest req) {
		String sqlState = findSqlState(e);
		String path = req.getRequestURI();
		String message;
		Map<String, String> fieldErrors = Map.of();

		if ("23503".equals(sqlState)) {
			message = "Operation conflicts with a referenced record.";
		} else if ("23505".equals(sqlState) || path.startsWith("/api/auth/register")) {
			if (path.startsWith("/api/auth/register") || (e.getMessage() != null && e.getMessage().toLowerCase().contains("email"))) {
				message = "Email is already registered";
				fieldErrors = Map.of("email", message);
			} else {
				message = "Duplicate record already exists.";
			}
		} else {
			message = "Request conflicts with existing data.";
		}

		return ResponseEntity.status(HttpStatus.CONFLICT).body(
				AppErrorController.buildErrorJson(HttpStatus.CONFLICT.value(), "CONFLICT", message, fieldErrors, path)
		);
	}

	private static String findSqlState(Throwable t) {
		for (Throwable cur = t; cur != null; cur = cur.getCause()) {
			if (cur instanceof SQLException sqlEx && sqlEx.getSQLState() != null) {
				return sqlEx.getSQLState();
			}
		}
		return null;
	}
}
