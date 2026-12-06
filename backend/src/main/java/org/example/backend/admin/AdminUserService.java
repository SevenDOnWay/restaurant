package org.example.backend.admin.user;

import jakarta.persistence.criteria.Predicate;
import org.example.backend.admin.user.AdminUserDtos.CreateStaffRequest;
import org.example.backend.admin.user.AdminUserDtos.UserResponse;
import org.example.backend.menu.PageResponse;
import org.example.backend.token.RefreshTokenRepository;
import org.example.backend.user.Role;
import org.example.backend.user.RoleRepository;
import org.example.backend.user.User;
import org.example.backend.user.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class AdminUserService {

    static final Set<Integer> PAGE_SIZES = Set.of(10, 20, 50, 100);
    private static final Map<String, String> SORT_FIELDS = Map.of(
            "name", "name", "email", "email", "createdAt", "createdAt", "active", "isActive");

    private final UserRepository users;
    private final RoleRepository roles;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder encoder;

    public AdminUserService(UserRepository users, RoleRepository roles,
                            RefreshTokenRepository refreshTokens, PasswordEncoder encoder) {
        this.users = users;
        this.roles = roles;
        this.refreshTokens = refreshTokens;
        this.encoder = encoder;
    }

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> search(String keyword, String role, Boolean active,
                                             int page, int size, String sort) {
        if (page < 0 || !PAGE_SIZES.contains(size)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page size must be 10, 20, 50 or 100");
        }
        Specification<User> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (keyword != null && !keyword.isBlank()) {
                String like = "%" + keyword.trim().toLowerCase() + "%";
                p.add(cb.or(cb.like(cb.lower(root.get("name")), like),
                        cb.like(cb.lower(root.get("email")), like),
                        cb.like(cb.lower(root.get("username")), like)));
            }
            if (role != null && !role.isBlank()) {
                p.add(cb.equal(root.get("role").get("name"), role.trim().toUpperCase()));
            }
            if (active != null) {
                p.add(cb.equal(root.get("isActive"), active));
            }
            return cb.and(p.toArray(new Predicate[0]));
        };
        Page<User> result = users.findAll(spec, PageRequest.of(page, size, toSort(sort)));
        return new PageResponse<>(result.getContent().stream().map(UserResponse::from).toList(),
                page, size, result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public UserResponse get(Long id) {
        return UserResponse.from(find(id));
    }

    @Transactional
    public UserResponse createStaff(CreateStaffRequest req) {
        String email = req.email().trim().toLowerCase();
        if (users.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
        }
        User u = new User();
        u.setName(req.name().trim());
        u.setEmail(email);
        u.setUsername(uniqueUsername(email));
        u.setPasswordHash(encoder.encode(req.password()));
        u.setIsActive(true);
        u.setRoleEntity(findRole(req.role()));
        u.setUpdatedAt(Instant.now());
        return UserResponse.from(users.save(u));
    }

    @Transactional
    public UserResponse changeRole(Long id, String newRole, String actingEmail) {
        User target = find(id);
        Role role = findRole(newRole);
        if (target.getRole().equals(role.getName())) {
            return UserResponse.from(target);
        }
        if (isSelf(target, actingEmail)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You cannot change your own role");
        }
        guardLastAdmin(target);
        target.setRoleEntity(role);
        target.setUpdatedAt(Instant.now());
        // Old sessions must not keep the previous role after the next refresh.
        refreshTokens.revokeAllForUser(target.getId());
        return UserResponse.from(users.save(target));
    }

    @Transactional
    public UserResponse deactivate(Long id, String actingEmail) {
        User target = find(id);
        if (!Boolean.TRUE.equals(target.getIsActive())) {
            return UserResponse.from(target);
        }
        if (isSelf(target, actingEmail)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You cannot deactivate your own account");
        }
        guardLastAdmin(target);
        target.setIsActive(false);
        target.setUpdatedAt(Instant.now());
        refreshTokens.revokeAllForUser(target.getId());
        return UserResponse.from(users.save(target));
    }

    @Transactional
    public UserResponse reactivate(Long id) {
        User target = find(id);
        target.setIsActive(true);
        target.setUpdatedAt(Instant.now());
        return UserResponse.from(users.save(target));
    }

    // ---- helpers ----

    private User find(Long id) {
        return users.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private Role findRole(String name) {
        return roles.findByName(name.trim().toUpperCase())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown role: " + name));
    }

    private static boolean isSelf(User target, String actingEmail) {
        return actingEmail != null && target.getEmail().equalsIgnoreCase(actingEmail);
    }

    /** Removing (demoting or deactivating) the last active ADMIN would lock everyone out. */
    private void guardLastAdmin(User target) {
        if ("ADMIN".equals(target.getRole()) && Boolean.TRUE.equals(target.getIsActive())
                && users.countActiveByRoleName("ADMIN") <= 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "At least one active ADMIN is required");
        }
    }

    private String uniqueUsername(String email) {
        String base = email.substring(0, email.indexOf('@')).toLowerCase().replaceAll("[^a-z0-9_.]", "");
        if (base.length() < 3) base = base + "usr";
        if (base.length() > 24) base = base.substring(0, 24);
        String candidate = base;
        int n = 1;
        while (users.existsByUsername(candidate)) {
            String suffix = String.valueOf(n++);
            candidate = base.substring(0, Math.min(base.length(), 30 - suffix.length())) + suffix;
        }
        return candidate;
    }

    private static Sort toSort(String sort) {
        String field = "createdAt";
        Sort.Direction dir = Sort.Direction.DESC;
        if (sort != null && !sort.isBlank()) {
            String[] parts = sort.split(":");
            String mapped = SORT_FIELDS.get(parts[0]);
            if (mapped == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot sort by " + parts[0]);
            }
            field = mapped;
            dir = parts.length > 1 && parts[1].equalsIgnoreCase("asc") ? Sort.Direction.ASC : Sort.Direction.DESC;
        }
        return Sort.by(new Sort.Order(dir, field), new Sort.Order(Sort.Direction.ASC, "id"));
    }
}
