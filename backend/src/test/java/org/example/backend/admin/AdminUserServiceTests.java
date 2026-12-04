package org.example.backend.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.example.backend.admin.user.AdminUserDtos.CreateStaffRequest;
import org.example.backend.admin.user.AdminUserService;
import org.example.backend.token.RefreshTokenRepository;
import org.example.backend.user.Role;
import org.example.backend.user.RoleRepository;
import org.example.backend.user.User;
import org.example.backend.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

/** Pure unit tests: no Spring context and no database needed. */
class AdminUserServiceTests {

    private final UserRepository users = mock(UserRepository.class);
    private final RoleRepository roles = mock(RoleRepository.class);
    private final RefreshTokenRepository tokens = mock(RefreshTokenRepository.class);
    private AdminUserService service;

    @BeforeEach
    void setUp() {
        service = new AdminUserService(users, roles, tokens, new BCryptPasswordEncoder());
        when(users.save(any(User.class))).thenAnswer(i -> i.getArgument(0));
        for (String n : new String[] {"ADMIN", "MANAGER", "CASHIER", "COOK", "CUSTOMER"}) {
            when(roles.findByName(n)).thenReturn(Optional.of(role(n)));
        }
    }

    private static Role role(String name) {
        Role r = new Role();
        r.setName(name);
        return r;
    }

    private User user(long unusedId, String email, String roleName, boolean active) {
        User u = new User();
        u.setEmail(email);
        u.setName(email);
        u.setUsername(email);
        u.setRoleEntity(role(roleName));
        u.setIsActive(active);
        when(users.findById(unusedId)).thenReturn(Optional.of(u));
        return u;
    }

    private static HttpStatus statusOf(ResponseStatusException e) {
        return HttpStatus.valueOf(e.getStatusCode().value());
    }

    @Test
    void createStaffHashesPasswordAndAssignsRole() {
        when(users.existsByEmail("cook@x.com")).thenReturn(false);
        var res = service.createStaff(new CreateStaffRequest("Cook", " Cook@X.com ", "password123", "COOK"));
        assertEquals("COOK", res.role());
        assertEquals("cook@x.com", res.email());
        assertTrue(res.active());
    }

    @Test
    void createStaffRejectsDuplicateEmail() {
        when(users.existsByEmail("a@x.com")).thenReturn(true);
        var e = assertThrows(ResponseStatusException.class,
                () -> service.createStaff(new CreateStaffRequest("A", "a@x.com", "password123", "COOK")));
        assertEquals(HttpStatus.CONFLICT, statusOf(e));
        verify(users, never()).save(any());
    }

    @Test
    void adminCannotDeactivateSelf() {
        user(1L, "admin@x.com", "ADMIN", true);
        var e = assertThrows(ResponseStatusException.class, () -> service.deactivate(1L, "ADMIN@x.com"));
        assertEquals(HttpStatus.CONFLICT, statusOf(e));
    }

    @Test
    void cannotDeactivateLastActiveAdmin() {
        user(2L, "other@x.com", "ADMIN", true);
        when(users.countActiveByRoleName("ADMIN")).thenReturn(1L);
        var e = assertThrows(ResponseStatusException.class, () -> service.deactivate(2L, "me@x.com"));
        assertEquals(HttpStatus.CONFLICT, statusOf(e));
    }

    @Test
    void deactivateRevokesRefreshTokens() {
        User u = user(3L, "cook@x.com", "COOK", true);
        var res = service.deactivate(3L, "admin@x.com");
        assertFalse(res.active());
        assertFalse(u.getIsActive());
        verify(tokens).revokeAllForUser(any());
    }

    @Test
    void reactivateRestoresAccess() {
        User u = user(4L, "cook@x.com", "COOK", false);
        assertTrue(service.reactivate(4L).active());
        assertTrue(u.getIsActive());
    }

    @Test
    void cannotChangeOwnRole() {
        user(5L, "admin@x.com", "ADMIN", true);
        var e = assertThrows(ResponseStatusException.class, () -> service.changeRole(5L, "COOK", "admin@x.com"));
        assertEquals(HttpStatus.CONFLICT, statusOf(e));
    }

    @Test
    void cannotDemoteLastAdmin() {
        user(6L, "other@x.com", "ADMIN", true);
        when(users.countActiveByRoleName("ADMIN")).thenReturn(1L);
        assertThrows(ResponseStatusException.class, () -> service.changeRole(6L, "MANAGER", "me@x.com"));
    }

    @Test
    void changeRoleUpdatesAndRevokesSessions() {
        User u = user(7L, "c@x.com", "CASHIER", true);
        assertEquals("MANAGER", service.changeRole(7L, "MANAGER", "admin@x.com").role());
        assertEquals("MANAGER", u.getRole());
        verify(tokens).revokeAllForUser(any());
    }

    @Test
    void unknownUserIs404() {
        when(users.findById(99L)).thenReturn(Optional.empty());
        var e = assertThrows(ResponseStatusException.class, () -> service.reactivate(99L));
        assertEquals(HttpStatus.NOT_FOUND, statusOf(e));
    }

    @Test
    void invalidPageSizeIs400() {
        var e = assertThrows(ResponseStatusException.class, () -> service.search(null, null, null, 0, 7, null));
        assertEquals(HttpStatus.BAD_REQUEST, statusOf(e));
    }
}
