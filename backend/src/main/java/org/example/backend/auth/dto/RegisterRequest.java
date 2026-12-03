package org.example.backend.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
		@NotBlank(message = "Name is required")
		@Size(min = 2, max = 50, message = "Name must be 2-50 characters")
		String name,

		@NotBlank(message = "Email is required")
		@Email(message = "Email is not valid")
		@Size(max = 120, message = "Email is too long")
		String email,

		@NotBlank(message = "Password is required")
		@Size(min = 8, max = 72, message = "Password must be 8-72 characters")
		@Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$", message = "Password needs at least one letter and one number")
		String password
) {}
