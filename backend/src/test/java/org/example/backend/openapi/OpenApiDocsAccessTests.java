package org.example.backend.openapi;

import org.example.backend.BackendApplication;
import org.example.backend.auth.jwt.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Who may load the API map (the spec behind Swagger UI). */
class OpenApiDocsAccessTests {

    static {
        BackendApplication.loadDotenv();
    }

    /** Default (APP_API_DOCS_PUBLIC unset or false): ADMIN and MANAGER only. */
    @Nested
    @SpringBootTest
    class Default {

        @Autowired private WebApplicationContext context;
        @Autowired private JwtService jwtService;
        private MockMvc mockMvc;

        @BeforeEach
        void setup() {
            mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        }

        @Test
        void anonymousGetsJson401() throws Exception {
            mockMvc.perform(get("/v3/api-docs"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        }

        @Test
        void otherRolesGet403() throws Exception {
            for (String role : new String[]{"CASHIER", "COOK", "CUSTOMER"}) {
                mockMvc.perform(get("/v3/api-docs").header("Authorization", OpenApiTestTokens.bearer(jwtService, role)))
                        .andExpect(status().isForbidden())
                        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
            }
        }

        @Test
        void adminAndManagerGetTheSpec() throws Exception {
            for (String role : new String[]{"ADMIN", "MANAGER"}) {
                mockMvc.perform(get("/v3/api-docs/3-operations").header("Authorization", OpenApiTestTokens.bearer(jwtService, role)))
                        .andExpect(status().isOk());
            }
        }

        @Test
        void swaggerUiPageItselfStillLoads() throws Exception {
            mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
            mockMvc.perform(get("/swagger-ui/swagger-initializer.js")).andExpect(status().isOk());
        }
    }

    /** APP_API_DOCS_PUBLIC=true opens the spec to everyone. */
    @Nested
    @SpringBootTest(properties = "app.api-docs.public=true")
    class PublicMode {

        @Autowired private WebApplicationContext context;

        @Test
        void anonymousGetsTheSpec() throws Exception {
            MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
                    .perform(get("/v3/api-docs")).andExpect(status().isOk());
        }
    }
}
