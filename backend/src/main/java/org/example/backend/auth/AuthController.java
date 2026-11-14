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

@RestController
@RequestMapping("/api")
public class AuthController {

	private final AuthService authService;

	public AuthController(AuthService authService) {
		this.authService = authService;
	}

	@PostMapping("/auth/register")
	public ResponseEntity<Map<String, String>> register(@Valid @RequestBody RegisterRequest req) {
		authService.register(req);
		return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("message", "Registered"));
	}

	@PostMapping("/auth/login")
	public AuthResponse login(@Valid @RequestBody LoginRequest req) {
		return authService.login(req);
	}

	@PostMapping("/auth/refresh")
	public AuthResponse refresh(@Valid @RequestBody RefreshRequest req) {
		return authService.refresh(req.refreshToken());
	}

	@PostMapping("/auth/logout")
	public ResponseEntity<Void> logout(@Valid @RequestBody RefreshRequest req) {
		authService.logout(req.refreshToken());
		return ResponseEntity.noContent().build();
	}

	/** Needs a valid access token. Handy for testing JWT in Postman. */
	@GetMapping("/me")
	public Map<String, Object> me(Authentication authentication) {
		return Map.of(
				"email", authentication.getName(),
				"roles", authentication.getAuthorities().stream().map(Object::toString).toList());
	}
}
