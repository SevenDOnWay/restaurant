package org.example.backend.auth;

import jakarta.validation.Valid;
import org.example.backend.auth.dto.AuthResponse;
import org.example.backend.auth.dto.LoginRequest;
import org.example.backend.auth.dto.RefreshRequest;
import org.example.backend.auth.dto.RegisterRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Auth", description = "Register, log in, refresh and revoke JWTs. Public except /api/me.")
@RestController
@RequestMapping("/api")
public class AuthController {

	private final AuthService authService;

	public AuthController(AuthService authService) {
		this.authService = authService;
	}

	@Operation(summary = "Register a customer account", description = "Creates a CUSTOMER. Password: 8-72 characters with a letter and a number.")
	@ApiResponse(responseCode = "201", description = "Registered")
	@ApiResponse(responseCode = "409", description = "Email already registered")
	@SecurityRequirements
	@PostMapping("/auth/register")
	public ResponseEntity<Map<String, String>> register(@Valid @RequestBody RegisterRequest req) {
		authService.register(req);
		return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("message", "Registered"));
	}

	@Operation(summary = "Log in", description = "Returns a 15-minute access token and a 7-day refresh token.")
	@ApiResponse(responseCode = "200", description = "OK")
	@ApiResponse(responseCode = "401", description = "Wrong email or password")
	@ApiResponse(responseCode = "403", description = "Account is deactivated")
	@SecurityRequirements
	@PostMapping("/auth/login")
	public AuthResponse login(@Valid @RequestBody LoginRequest req) {
		return authService.login(req);
	}

	@Operation(summary = "Refresh tokens", description = "Exchanges a refresh token for a new access + refresh token pair.")
	@ApiResponse(responseCode = "200", description = "OK")
	@ApiResponse(responseCode = "401", description = "Refresh token invalid, expired or revoked")
	@SecurityRequirements
	@PostMapping("/auth/refresh")
	public AuthResponse refresh(@Valid @RequestBody RefreshRequest req) {
		return authService.refresh(req.refreshToken());
	}

	@Operation(summary = "Log out", description = "Revokes the refresh token.")
	@ApiResponse(responseCode = "204", description = "Logged out")
	@SecurityRequirements
	@PostMapping("/auth/logout")
	public ResponseEntity<Void> logout(@Valid @RequestBody RefreshRequest req) {
		authService.logout(req.refreshToken());
		return ResponseEntity.noContent().build();
	}

	/** Needs a valid access token. Handy for testing JWT in Postman. */
	@Operation(summary = "Current user", description = "Email and roles of the access token. Handy for checking a token.")
	@GetMapping("/me")
	public Map<String, Object> me(Authentication authentication) {
		return Map.of(
				"email", authentication.getName(),
				"roles", authentication.getAuthorities().stream().map(Object::toString).toList());
	}
}
