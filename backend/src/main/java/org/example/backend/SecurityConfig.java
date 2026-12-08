package org.example.backend;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;

import org.example.backend.auth.jwt.JwtAuthFilter;
import org.example.backend.auth.jwt.JwtService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationDecision;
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

import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.ObjectMapper;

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
	public SecurityFilterChain filterChain(HttpSecurity http, JwtService jwtService, ObjectMapper objectMapper,
			@Value("${app.api-docs.public:false}") boolean apiDocsPublic) throws Exception {
		http
				.cors(Customizer.withDefaults())
				.csrf(csrf -> csrf.disable())
				.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.exceptionHandling(e -> e
						.authenticationEntryPoint((req, res, ex) -> {
							String path = req.getRequestURI();
							if (AppErrorController.isApiRequest(req, path)) {
								writeJsonError(res, objectMapper, HttpStatus.UNAUTHORIZED.value(), "Authentication required.", path);
							} else {
								res.sendRedirect("/?login=1");
							}
						})
						.accessDeniedHandler((req, res, ex) -> {
							String path = req.getRequestURI();
							if (AppErrorController.isApiRequest(req, path)) {
								writeJsonError(res, objectMapper, HttpStatus.FORBIDDEN.value(), "You do not have permission to access this resource.", path);
							} else {
								req.setAttribute(RequestDispatcher.ERROR_STATUS_CODE, HttpStatus.FORBIDDEN.value());
								req.setAttribute(RequestDispatcher.ERROR_REQUEST_URI, path);
								req.getRequestDispatcher("/error").forward(req, res);
							}
						})
				)
				.authorizeHttpRequests(auth -> auth
						// Lets the kitchen event stream finish; the first request was already checked
						.dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()
						// React static files
						.requestMatchers("/", "/index.html", "/assets/**", "/*.svg", "/favicon.ico").permitAll()
						// API map: the Swagger UI page and its static files load for anyone, but the spec
						// (the list of endpoints) is ADMIN/MANAGER only unless app.api-docs.public=true
						.requestMatchers("/swagger-ui.html", "/swagger-ui/**").permitAll()
						// JSON and YAML forms, whole spec and per group (/v3/api-docs.yaml is not under /v3/api-docs/)
						.requestMatchers("/v3/api-docs", "/v3/api-docs/**", "/v3/api-docs.yaml", "/v3/api-docs.yaml/**")
						.access(apiDocsPublic
								? (authentication, context) -> new AuthorizationDecision(true)
								: AuthorityAuthorizationManager.hasAnyRole("ADMIN", "MANAGER"))
						// Public Auth endpoints
						.requestMatchers("/api/auth/**").permitAll()
						// Allow public booking endpoints
						.requestMatchers("/api/bookings/**").permitAll()

						// Public menu; managing dishes is for ADMIN and MANAGER
						.requestMatchers(HttpMethod.GET, "/api/menu").permitAll()
						.requestMatchers("/api/menu-items/**", "/api/categories").hasAnyRole("ADMIN", "MANAGER")

						// Shopping Cart for Customers
						.requestMatchers("/api/cart/**").hasRole("CUSTOMER")
						// User administration is ADMIN only
						.requestMatchers("/api/admin/**").hasRole("ADMIN")

						// Role-Based Access Control for Staff Modules
						.requestMatchers("/api/dashboard/**", "/api/inventory/**", "/api/ingredients/**").hasAnyRole("ADMIN", "MANAGER")
						.requestMatchers("/api/pos/**").hasAnyRole("CASHIER", "MANAGER", "ADMIN")
						.requestMatchers("/api/kitchen/**").hasAnyRole("COOK", "MANAGER", "ADMIN")

						// Everything else under /api requires valid authentication
						.requestMatchers("/api/**").authenticated()
						.anyRequest().permitAll()
				)
				.addFilterBefore(new JwtAuthFilter(jwtService), UsernamePasswordAuthenticationFilter.class);

		return http.build();
	}

	private static void writeJsonError(HttpServletResponse res, ObjectMapper objectMapper, int status, String message, String path) throws IOException {
		res.setStatus(status);
		res.setContentType(MediaType.APPLICATION_JSON_VALUE);
		res.setCharacterEncoding("UTF-8");
		objectMapper.writeValue(res.getWriter(), AppErrorController.buildErrorJson(status, message, path));
	}
}
