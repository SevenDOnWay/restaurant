package org.example.backend.auth.jwt;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.example.backend.user.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.Optional;

@Service
public class JwtService {

	private final byte[] secret;
	private final long accessMinutes;

	public JwtService(@Value("${app.jwt.secret}") String secret,
					  @Value("${app.jwt.access-minutes:15}") long accessMinutes) {
		this.secret = secret.getBytes(StandardCharsets.UTF_8);
		if (this.secret.length < 32) {
			throw new IllegalStateException("app.jwt.secret must be at least 32 characters");
		}
		this.accessMinutes = accessMinutes;
	}

	public String generateAccessToken(User user) {
		try {
			Instant now = Instant.now();
			JWTClaimsSet claims = new JWTClaimsSet.Builder()
					.subject(user.getEmail())
					.claim("role", user.getRole())
					.issueTime(Date.from(now))
					.expirationTime(Date.from(now.plus(accessMinutes, ChronoUnit.MINUTES)))
					.build();
			SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
			jwt.sign(new MACSigner(secret));
			return jwt.serialize();
		} catch (JOSEException e) {
			throw new IllegalStateException("Could not sign token", e);
		}
	}

	/** Returns the claims if the signature is valid and the token has not expired. */
	public Optional<JWTClaimsSet> validate(String token) {
		try {
			SignedJWT jwt = SignedJWT.parse(token);
			if (!jwt.verify(new MACVerifier(secret))) {
				return Optional.empty();
			}
			JWTClaimsSet claims = jwt.getJWTClaimsSet();
			Date exp = claims.getExpirationTime();
			if (exp == null || exp.before(new Date())) {
				return Optional.empty();
			}
			return Optional.of(claims);
		} catch (ParseException | JOSEException e) {
			return Optional.empty();
		}
	}
}
