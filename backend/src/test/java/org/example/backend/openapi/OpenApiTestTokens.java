package org.example.backend.openapi;

import org.example.backend.auth.jwt.JwtService;
import org.example.backend.user.Role;
import org.example.backend.user.User;

/** Builds "Bearer ..." headers for a role without touching the database. */
final class OpenApiTestTokens {

    private OpenApiTestTokens() {}

    static String bearer(JwtService jwtService, String roleName) {
        Role role = new Role();
        role.setName(roleName);
        User user = new User();
        user.setEmail(roleName.toLowerCase() + "@test.com");
        user.setName("Test " + roleName);
        user.setUsername("test_" + roleName.toLowerCase());
        user.setRoleEntity(role);
        return "Bearer " + jwtService.generateAccessToken(user);
    }
}
