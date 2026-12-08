package org.example.backend;

import org.example.backend.auth.jwt.JwtService;
import org.example.backend.user.Role;
import org.example.backend.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class SecurityAuthorizationTests {

    static {
        BackendApplication.loadDotenv();
    }

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JwtService jwtService;

    private MockMvc mockMvc;

    @BeforeEach
    void setup() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    private String createToken(String email, String roleName) {
        User user = new User();
        user.setEmail(email);
        user.setName("Test " + roleName);
        user.setUsername("test_" + roleName.toLowerCase());

        Role role = new Role();
        role.setName(roleName);
        user.setRoleEntity(role);

        return jwtService.generateAccessToken(user);
    }

    @Test
    void testDashboardSecurity() throws Exception {
        // 1. Unauthenticated request to /api/dashboard/revenue -> 401 Unauthorized
        mockMvc.perform(get("/api/dashboard/revenue"))
                .andExpect(status().isUnauthorized());

        // 2. Customer token -> 403 Forbidden
        String customerToken = createToken("cust@test.com", "CUSTOMER");
        mockMvc.perform(get("/api/dashboard/revenue")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        // 3. Admin token -> 200 OK
        String adminToken = createToken("admin@test.com", "ADMIN");
        mockMvc.perform(get("/api/dashboard/revenue")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // 4. Manager token -> 200 OK
        String managerToken = createToken("manager@test.com", "MANAGER");
        mockMvc.perform(get("/api/dashboard/revenue")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk());
    }

    @Test
    void testPosSecurity() throws Exception {
        // 1. Unauthenticated -> 401 Unauthorized
        mockMvc.perform(get("/api/pos/tables"))
                .andExpect(status().isUnauthorized());

        // 2. Customer token -> 403 Forbidden
        String customerToken = createToken("cust@test.com", "CUSTOMER");
        mockMvc.perform(get("/api/pos/tables")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        // 3. Cashier token -> 200 OK
        String cashierToken = createToken("cashier@test.com", "CASHIER");
        mockMvc.perform(get("/api/pos/tables")
                        .header("Authorization", "Bearer " + cashierToken))
                .andExpect(status().isOk());

        // 4. Manager token -> 200 OK
        String managerToken = createToken("manager@test.com", "MANAGER");
        mockMvc.perform(get("/api/pos/tables")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk());
    }

    @Test
    void testInventorySecurity() throws Exception {
        // 1. Unauthenticated -> 401 Unauthorized
        mockMvc.perform(get("/api/inventory/items"))
                .andExpect(status().isUnauthorized());

        // 2. Cashier token -> 403 Forbidden
        String cashierToken = createToken("cashier@test.com", "CASHIER");
        mockMvc.perform(get("/api/inventory/items")
                        .header("Authorization", "Bearer " + cashierToken))
                .andExpect(status().isForbidden());

        // 3. Admin token -> 200 OK
        String adminToken = createToken("admin@test.com", "ADMIN");
        mockMvc.perform(get("/api/inventory/items")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void testKitchenSecurity() throws Exception {
        // 1. Unauthenticated -> 401 Unauthorized
        mockMvc.perform(get("/api/kitchen/tickets"))
                .andExpect(status().isUnauthorized());

        // 2. Customer token -> 403 Forbidden
        String customerToken = createToken("cust@test.com", "CUSTOMER");
        mockMvc.perform(get("/api/kitchen/tickets")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        // 3. Cashier token -> 403 Forbidden
        String cashierToken = createToken("cashier@test.com", "CASHIER");
        mockMvc.perform(get("/api/kitchen/tickets")
                        .header("Authorization", "Bearer " + cashierToken))
                .andExpect(status().isForbidden());

        // 4. Cook token -> 200 OK
        String cookToken = createToken("cook@test.com", "COOK");
        mockMvc.perform(get("/api/kitchen/tickets")
                        .header("Authorization", "Bearer " + cookToken))
                .andExpect(status().isOk());

        // 5. Manager token -> 200 OK
        String managerToken = createToken("manager@test.com", "MANAGER");
        mockMvc.perform(get("/api/kitchen/tickets")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk());
    }

    @Test
    void testAdminUsersSecurity() throws Exception {
        // 1. Unauthenticated -> 401
        mockMvc.perform(get("/api/admin/users"))
                .andExpect(status().isUnauthorized());

        // 2. Customer and Manager -> 403 (ADMIN only)
        for (String role : new String[] {"CUSTOMER", "MANAGER"}) {
            mockMvc.perform(get("/api/admin/users")
                            .header("Authorization", "Bearer " + createToken(role + "@test.com", role)))
                    .andExpect(status().isForbidden());
        }

        // 3. Admin -> 200
        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + createToken("admin@test.com", "ADMIN")))
                .andExpect(status().isOk());
    }
}
