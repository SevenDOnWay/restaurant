package org.example.backend;

import org.example.backend.auth.jwt.JwtAuthFilter;
import org.example.backend.auth.jwt.JwtService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	/**
	 * Login is done by AuthService, not by Spring's built-in user store.
	 * This empty bean also removes the "Using generated security password" warning.
	 */
	@Bean
	public UserDetailsService userDetailsService() {
		return username -> { throw new UsernameNotFoundException(username); };
	}

	@Bean
	public CorsConfigurationSource corsConfigurationSource() {
		CorsConfiguration config = new CorsConfiguration();
		config.setAllowedOriginPatterns(List.of("http://localhost:[*]", "http://127.0.0.1:[*]"));
		config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
		config.setAllowedHeaders(List.of("*"));
		config.setAllowCredentials(true);

		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/**", config);
		return source;
	}

	@Bean
	public SecurityFilterChain filterChain(HttpSecurity http, JwtService jwtService) throws Exception {
		http
				.cors(Customizer.withDefaults())
				.csrf(csrf -> csrf.disable())
				.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
				.authorizeHttpRequests(auth -> auth
						// React static files
						.requestMatchers("/", "/index.html", "/assets/**", "/*.svg", "/favicon.ico").permitAll()
						// Public Auth endpoints
						.requestMatchers("/api/auth/**").permitAll()
						// Allow public booking endpoints
						.requestMatchers("/api/bookings/**").permitAll()

						// Public menu; managing dishes is for ADMIN and MANAGER
						.requestMatchers(HttpMethod.GET, "/api/menu").permitAll()
						.requestMatchers("/api/menu-items/**", "/api/categories").hasAnyRole("ADMIN", "MANAGER")

						// Role-Based Access Control for Staff Modules
						.requestMatchers("/api/dashboard/**", "/api/inventory/**").hasAnyRole("ADMIN", "MANAGER")
						.requestMatchers("/api/pos/**").hasAnyRole("CASHIER", "MANAGER", "ADMIN")
						.requestMatchers("/api/kitchen/**").hasAnyRole("COOK", "MANAGER", "ADMIN")

						// Everything else under /api requires valid authentication
						.requestMatchers("/api/**").authenticated()
						.anyRequest().permitAll()
				)
				.addFilterBefore(new JwtAuthFilter(jwtService), UsernamePasswordAuthenticationFilter.class);

		return http.build();
	}
}
