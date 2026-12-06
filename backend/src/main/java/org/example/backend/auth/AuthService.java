package org.example.backend.auth;

import org.example.backend.auth.dto.AuthResponse;
import org.example.backend.auth.dto.LoginRequest;
import org.example.backend.auth.dto.RegisterRequest;
import org.example.backend.auth.jwt.JwtService;
import org.example.backend.token.RefreshToken;
import org.example.backend.token.RefreshTokenRepository;
import org.example.backend.user.Role;
import org.example.backend.user.RoleRepository;
import org.example.backend.user.User;
import org.example.backend.user.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;

@Service
public class AuthService {

	private static final SecureRandom RANDOM = new SecureRandom();

	private final UserRepository users;
	private final RoleRepository roles;
	private final RefreshTokenRepository refreshTokens;
	private final PasswordEncoder encoder;
	private final JwtService jwt;
	private final JdbcTemplate jdbcTemplate;
	private final long refreshDays;

	public AuthService(UserRepository users, RoleRepository roles, RefreshTokenRepository refreshTokens,
					   PasswordEncoder encoder, JwtService jwt, JdbcTemplate jdbcTemplate,
					   @Value("${app.jwt.refresh-days:7}") long refreshDays) {
		this.users = users;
		this.roles = roles;
		this.refreshTokens = refreshTokens;
		this.encoder = encoder;
		this.jwt = jwt;
		this.jdbcTemplate = jdbcTemplate;
		this.refreshDays = refreshDays;
	}


	@Transactional
	public void register(RegisterRequest req) {
		String email = req.email().trim().toLowerCase();
		if (users.existsByEmail(email)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
		}

		User user = new User();
		user.setName(req.name().trim());
		user.setEmail(email);
		user.setUsername(generateUniqueUsername(email));
		user.setPasswordHash(encoder.encode(req.password()));
		user.setIsActive(true);
		user.setUpdatedAt(Instant.now());

		Role customerRole = roles.findByName("CUSTOMER")
				.orElseGet(() -> roles.findById(5L).orElse(null));
		user.setRoleEntity(customerRole);

		User saved = users.save(user);

		// Initialize customer profile record in customer_profiles table
		try {
			jdbcTemplate.update("""
				INSERT INTO customer_profiles (user_id, loyalty_points, marketing_opt_in, created_at, updated_at, created_by, updated_by)
				VALUES (?, 0, false, NOW(), NOW(), ?, ?)
				ON CONFLICT (user_id) DO NOTHING
			""", saved.getId(), saved.getId(), saved.getId());
		} catch (Exception ignored) {
			// In case customer_profiles table does not exist or triggers handle it
		}
	}

	private String generateUniqueUsername(String email) {
		String prefix = email.contains("@") ? email.substring(0, email.indexOf('@')).toLowerCase() : email.toLowerCase();
		String sanitized = prefix.replaceAll("[^a-z0-9_.]", "");
		if (sanitized.length() < 3) {
			sanitized = (sanitized + "usr").substring(0, Math.min(30, (sanitized + "usr").length()));
		}
		if (sanitized.length() > 24) {
			sanitized = sanitized.substring(0, 24);
		}

		String candidate = sanitized;
		int counter = 1;
		while (users.existsByUsername(candidate)) {
			String suffix = String.valueOf(counter++);
			candidate = sanitized.substring(0, Math.min(sanitized.length(), 30 - suffix.length())) + suffix;
		}
		return candidate;
	}

	@Transactional
	public AuthResponse login(LoginRequest req) {
		// Same message for "no such email" and "wrong password".
		User user = users.findByEmail(req.email().trim().toLowerCase())
				.filter(u -> encoder.matches(req.password(), u.getPasswordHash()))
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));
		requireActive(user);
		return issueTokens(user);
	}

	/** Rotation: the old refresh token is revoked and a new pair is issued. */
	@Transactional
	public AuthResponse refresh(String rawRefreshToken) {
		RefreshToken stored = refreshTokens.findByTokenHash(sha256(rawRefreshToken))
				.filter(t -> !t.isRevoked() && t.getExpiresAt().isAfter(Instant.now()))
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Session expired, please log in again"));
		stored.setRevoked(true);
		requireActive(stored.getUser());
		return issueTokens(stored.getUser());
	}

	@Transactional
	public void logout(String rawRefreshToken) {
		refreshTokens.findByTokenHash(sha256(rawRefreshToken)).ifPresent(t -> t.setRevoked(true));
	}

	private static void requireActive(User user) {
		if (!Boolean.TRUE.equals(user.getIsActive())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account is deactivated");
		}
	}

	private AuthResponse issueTokens(User user) {
		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

		RefreshToken token = new RefreshToken();
		token.setUser(user);
		token.setTokenHash(sha256(raw));
		token.setExpiresAt(Instant.now().plus(refreshDays, ChronoUnit.DAYS));
		refreshTokens.save(token);

		return new AuthResponse(jwt.generateAccessToken(user), raw, user.getName(), user.getEmail(), user.getRole());
	}

	private static String sha256(String value) {
		try {
			MessageDigest md = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(md.digest(value.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
