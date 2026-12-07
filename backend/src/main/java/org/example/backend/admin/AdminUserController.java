package org.example.backend.admin.user;

import jakarta.validation.Valid;
import org.example.backend.admin.user.AdminUserDtos.CreateStaffRequest;
import org.example.backend.admin.user.AdminUserDtos.UpdateRoleRequest;
import org.example.backend.admin.user.AdminUserDtos.UserResponse;
import org.example.backend.menu.PageResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Admin: users", description = "Staff and customer accounts. ADMIN only.")
@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final AdminUserService service;

    public AdminUserController(AdminUserService service) {
        this.service = service;
    }

    @Operation(summary = "Search users", description = "Filter by keyword (name or email), role and active. Page size must be 10, 20, 50 or 100; page is zero-based.")
    @GetMapping
    public PageResponse<UserResponse> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @Parameter(description = "One sort key: name, email, createdAt or active, as field:asc or field:desc", example = "createdAt:desc")
            @RequestParam(required = false) String sort) {
        return service.search(keyword, role, active, page, size, sort);
    }

    @Operation(summary = "Get a user")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "User not found")
    @GetMapping("/{id}")
    public UserResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @Operation(summary = "Create a staff account", description = "role: ADMIN, MANAGER, CASHIER or COOK.")
    @ApiResponse(responseCode = "201", description = "Created")
    @ApiResponse(responseCode = "409", description = "Email already registered")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse create(@Valid @RequestBody CreateStaffRequest req) {
        return service.createStaff(req);
    }

    @Operation(summary = "Change a user's role")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "User not found")
    @ApiResponse(responseCode = "409", description = "Changing your own role, or removing the last active admin")
    @PatchMapping("/{id}/role")
    public UserResponse changeRole(@PathVariable Long id, @Valid @RequestBody UpdateRoleRequest req,
                                   Authentication auth) {
        return service.changeRole(id, req.role(), auth.getName());
    }

    @Operation(summary = "Deactivate a user", description = "Blocks login and revokes their refresh tokens.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "User not found")
    @ApiResponse(responseCode = "409", description = "Cannot deactivate yourself or the last active admin")
    @PatchMapping("/{id}/deactivate")
    public UserResponse deactivate(@PathVariable Long id, Authentication auth) {
        return service.deactivate(id, auth.getName());
    }

    @Operation(summary = "Reactivate a user")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "User not found")
    @PatchMapping("/{id}/reactivate")
    public UserResponse reactivate(@PathVariable Long id) {
        return service.reactivate(id);
    }
}
