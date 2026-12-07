package org.example.backend.openapi;

import org.example.backend.BackendApplication;
import org.example.backend.auth.jwt.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Content of the API map, loaded as an ADMIN. Access rules are in OpenApiDocsAccessTests. */
@SpringBootTest
class OpenApiDocsTests {

    static {
        BackendApplication.loadDotenv();
    }

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JwtService jwtService;

    private MockMvc mockMvc;

    private String admin() {
        return OpenApiTestTokens.bearer(jwtService, "ADMIN");
    }

    @BeforeEach
    void setup() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void specCoversEveryControllerAndDefinesJwtLogin() throws Exception {
        mockMvc.perform(get("/v3/api-docs/0-all").header("Authorization", admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Restaurant Management API"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.components.schemas", hasKey("ApiError")))
                // one path per controller
                .andExpect(jsonPath("$.paths", hasKey("/api/auth/login")))
                .andExpect(jsonPath("$.paths", hasKey("/api/menu")))
                .andExpect(jsonPath("$.paths", hasKey("/api/menu-items/{id}")))
                .andExpect(jsonPath("$.paths", hasKey("/api/bookings")))
                .andExpect(jsonPath("$.paths", hasKey("/api/cart/checkout")))
                .andExpect(jsonPath("$.paths", hasKey("/api/pos/orders/{id}/cancel")))
                .andExpect(jsonPath("$.paths", hasKey("/api/kitchen/stream")))
                .andExpect(jsonPath("$.paths", hasKey("/api/ingredients/{id}/adjust")))
                .andExpect(jsonPath("$.paths", hasKey("/api/inventory/items")))
                .andExpect(jsonPath("$.paths", hasKey("/api/dashboard/revenue")))
                .andExpect(jsonPath("$.paths", hasKey("/api/admin/users")))
                // non-API controllers stay out of the map
                .andExpect(jsonPath("$.paths", not(hasKey("/menu"))))
                .andExpect(jsonPath("$.paths", not(hasKey("/error"))));
    }

    @Test
    void publicEndpointsNeedNoTokenAndSecuredOnesDocumentErrors() throws Exception {
        mockMvc.perform(get("/v3/api-docs/0-all").header("Authorization", admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/auth/login'].post.security", empty()))
                .andExpect(jsonPath("$.paths['/api/menu'].get.security", empty()))
                .andExpect(jsonPath("$.paths['/api/pos/orders/{id}/cancel'].post.summary").value("Cancel an order"))
                .andExpect(jsonPath("$.paths['/api/pos/orders/{id}/cancel'].post.responses", hasKey("409")))
                .andExpect(jsonPath("$.paths['/api/pos/orders/{id}/cancel'].post.responses", hasKey("401")))
                .andExpect(jsonPath("$.paths['/api/pos/orders/{id}/cancel'].post.responses['200'].content").exists())
                // login is public but documents its own 401 (wrong password)
                .andExpect(jsonPath("$.paths['/api/auth/login'].post.responses", hasKey("401")))
                // the raw MultiValueMap is hidden; sort is documented instead
                .andExpect(jsonPath("$.paths['/api/menu-items'].get.parameters[?(@.name == 'params')]", empty()))
                .andExpect(jsonPath("$.paths['/api/menu-items'].get.parameters[?(@.name == 'sort')]", not(empty())));
    }

    @Test
    void bookingErrorsUseTheBookingHandlersShape() throws Exception {
        String reserve = "$.paths['/api/bookings'].post.responses";
        String ref = ".content['application/json'].schema['$ref']";
        mockMvc.perform(get("/v3/api-docs/0-all").header("Authorization", admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.schemas", hasKey("BookingError")))
                // 400 comes from BookingExceptionHandler
                .andExpect(jsonPath(reserve + "['400']" + ref).value("#/components/schemas/BookingError"))
                // 409 (slot full) is a ResponseStatusException -> shared handler
                .andExpect(jsonPath(reserve + "['409']" + ref).value("#/components/schemas/ApiError"))
                // other modules keep the shared shape
                .andExpect(jsonPath("$.paths['/api/pos/orders'].post.responses['400']" + ref)
                        .value("#/components/schemas/ApiError"))
                // declared error codes must not show the success type (springdoc's default)
                .andExpect(jsonPath("$.paths['/api/pos/orders/{id}/cancel'].post.responses['409']" + ref)
                        .value("#/components/schemas/ApiError"))
                .andExpect(jsonPath("$.paths['/api/pos/orders/{id}/cancel'].post.responses['200']" + ref)
                        .value("#/components/schemas/PayOrderResponse"));
    }

    @Test
    void everyGroupIsServed() throws Exception {
        for (String group : new String[]{"0-all", "1-public", "2-customer", "3-operations", "4-back-office", "5-admin"}) {
            mockMvc.perform(get("/v3/api-docs/" + group).header("Authorization", admin())).andExpect(status().isOk());
        }
        mockMvc.perform(get("/v3/api-docs/swagger-config").header("Authorization", admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.urls.length()").value(6));
    }

    @Test
    void swaggerUiSendsTheWebAppToken() throws Exception {
        mockMvc.perform(get("/swagger-ui/swagger-initializer.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("localStorage.getItem('token')")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("requestInterceptor")));
    }
}
