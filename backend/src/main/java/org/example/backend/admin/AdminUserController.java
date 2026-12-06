package org.example.backend.admin.user;

import jakarta.validation.Valid;
import org.example.backend.admin.user.AdminUserDtos.CreateStaffRequest;
import org.example.backend.admin.user.AdminUserDtos.UpdateRoleRequest;
import org.example.backend.admin.user.AdminUserDtos.UserResponse;
import org.example.backend.menu.PageResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final AdminUserService service;

    public AdminUserController(AdminUserService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<UserResponse> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String sort) {
        return service.search(keyword, role, active, page, size, sort);
    }

    @GetMapping("/{id}")
    public UserResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse create(@Valid @RequestBody CreateStaffRequest req) {
        return service.createStaff(req);
    }

    @PatchMapping("/{id}/role")
    public UserResponse changeRole(@PathVariable Long id, @Valid @RequestBody UpdateRoleRequest req,
                                   Authentication auth) {
        return service.changeRole(id, req.role(), auth.getName());
    }

    @PatchMapping("/{id}/deactivate")
    public UserResponse deactivate(@PathVariable Long id, Authentication auth) {
        return service.deactivate(id, auth.getName());
    }

    @PatchMapping("/{id}/reactivate")
    public UserResponse reactivate(@PathVariable Long id) {
        return service.reactivate(id);
    }
}
