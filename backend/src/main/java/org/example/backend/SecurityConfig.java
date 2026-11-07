package org.example.backend;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

	@Bean
	public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
		http
				.authorizeHttpRequests(auth -> auth
						// Allow public access to React static assets and test API
						.requestMatchers("/", "/index.html", "/assets/**", "/*.svg", "/favicon.ico", "/api/test/**").permitAll()
						// Protect your future API endpoints
						.requestMatchers("/api/**").authenticated()
						.anyRequest().permitAll()
				)
				.csrf(csrf -> csrf.disable());

		return http.build();
	}
}
