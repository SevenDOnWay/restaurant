package org.example.backend.admin.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.example.backend.user.User;

import java.time.Instant;

public final class AdminUserDtos {
    private AdminUserDtos() {}

    public record CreateStaffRequest(
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Email @Size(max = 120) String email,
            @NotBlank @Size(min = 8, max = 72, message = "Password must be 8-72 characters") String password,
            @NotBlank @Pattern(regexp = "ADMIN|MANAGER|CASHIER|COOK", message = "Role must be ADMIN, MANAGER, CASHIER or COOK") String role) {}

    public record UpdateRoleRequest(
            @NotBlank @Pattern(regexp = "ADMIN|MANAGER|CASHIER|COOK|CUSTOMER", message = "Unknown role") String role) {}

    public record UserResponse(Long id, String username, String name, String email, String role,
                               boolean active, Instant createdAt, Instant updatedAt) {
        public static UserResponse from(User u) {
            return new UserResponse(u.getId(), u.getUsername(), u.getName(), u.getEmail(), u.getRole(),
                    Boolean.TRUE.equals(u.getIsActive()), u.getCreatedAt(), u.getUpdatedAt());
        }
    }
}
