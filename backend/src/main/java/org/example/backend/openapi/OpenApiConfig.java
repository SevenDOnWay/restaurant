package org.example.backend.openapi;

import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import java.util.Map;

import org.springdoc.core.customizers.GlobalOpenApiCustomizer;
import org.springdoc.core.models.GroupedOpenApi;
import org.springdoc.core.properties.SwaggerUiConfigProperties;
import org.springdoc.core.properties.SwaggerUiOAuthProperties;
import org.springdoc.core.providers.ObjectMapperProvider;
import org.springdoc.webmvc.ui.SwaggerIndexTransformer;
import org.springdoc.webmvc.ui.SwaggerWelcomeCommon;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI spec and Swagger UI ("API map"): /swagger-ui.html, raw spec at /v3/api-docs.
 * Groups mirror the access rules in SecurityConfig. The spec is ADMIN/MANAGER only by default.
 */
@Configuration
public class OpenApiConfig {

    static final String BEARER = "bearerAuth";
    private static final String ERROR_SCHEMA = "ApiError";
    private static final String BOOKING_ERROR_SCHEMA = "BookingError";
    /** BookingExceptionHandler formats these codes for /api/bookings with its own body. */
    private static final java.util.Set<String> BOOKING_HANDLER_CODES = java.util.Set.of("400", "404");

    private static final String DESCRIPTION = """
            REST API of the Restaurant Management System. This map is for ADMIN and MANAGER users
            (open it from the profile menu of the web app).

            **Log in:** call `POST /api/auth/login`, copy `token`, click **Authorize** and paste it.
            If you are already logged into the web app in this browser, its token is sent automatically.
            Access tokens last 15 minutes; use `POST /api/auth/refresh` (or any page of the app) to renew.

            | Role | Can use |
            |---|---|
            | anyone | auth, public menu, bookings |
            | CUSTOMER | cart and checkout |
            | CASHIER | POS |
            | COOK | kitchen display |
            | MANAGER | POS, kitchen, menu, inventory, dashboard |
            | ADMIN | everything, including user administration |

            Use the **group** selector at the top right to view one area at a time.
            """;

    @Bean
    public OpenAPI restaurantOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Restaurant Management API")
                        .version("v1")
                        .description(DESCRIPTION))
                .addServersItem(new Server().url("/").description("This server"))
                .components(new Components()
                        .addSecuritySchemes(BEARER, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Access token from POST /api/auth/login")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }

    /** Swagger UI sends the web app's JWT; see SwaggerTokenIndexTransformer. */
    @Bean
    public SwaggerIndexTransformer indexPageTransformer(SwaggerUiConfigProperties swaggerUiConfig,
                                                        SwaggerUiOAuthProperties swaggerUiOAuthProperties,
                                                        SwaggerWelcomeCommon swaggerWelcomeCommon,
                                                        ObjectMapperProvider objectMapperProvider) {
        return new SwaggerTokenIndexTransformer(swaggerUiConfig, swaggerUiOAuthProperties,
                swaggerWelcomeCommon, objectMapperProvider);
    }

    // ---- Groups: the "map" shown in the selector at the top of Swagger UI ----

    @Bean
    public GroupedOpenApi allApi() {
        return group("0-all", "0. All endpoints", "/api/**");
    }

    @Bean
    public GroupedOpenApi publicApi() {
        return group("1-public", "1. Public: auth, menu, bookings",
                "/api/auth/**", "/api/me", "/api/menu", "/api/bookings/**");
    }

    @Bean
    public GroupedOpenApi customerApi() {
        return group("2-customer", "2. Customer: cart & checkout", "/api/cart/**");
    }

    @Bean
    public GroupedOpenApi operationsApi() {
        return group("3-operations", "3. Operations: POS & kitchen", "/api/pos/**", "/api/kitchen/**");
    }

    @Bean
    public GroupedOpenApi backOfficeApi() {
        return group("4-back-office", "4. Back office: menu, inventory, dashboard",
                "/api/menu-items/**", "/api/categories", "/api/ingredients/**",
                "/api/inventory/**", "/api/dashboard/**");
    }

    @Bean
    public GroupedOpenApi adminApi() {
        return group("5-admin", "5. Admin: users", "/api/admin/**");
    }

    private static GroupedOpenApi group(String name, String displayName, String... paths) {
        return GroupedOpenApi.builder().group(name).displayName(displayName).pathsToMatch(paths).build();
    }

    /**
     * Documents the shared error body once: registers the ApiError schema and adds the standard
     * error responses to every operation (401/403 only where a login is required).
     * /api/bookings is the exception for 400/404: BookingExceptionHandler returns BookingError there.
     */
    @Bean
    public GlobalOpenApiCustomizer standardErrorResponses() {
        return openApi -> {
            Components components = openApi.getComponents() != null ? openApi.getComponents() : new Components();
            openApi.setComponents(components);
            Map<String, Schema> schemas = ModelConverters.getInstance().read(ApiErrorDoc.class);
            schemas.forEach(components::addSchemas);
            ModelConverters.getInstance().read(BookingErrorDoc.class).forEach(components::addSchemas);

            if (openApi.getPaths() == null) return;
            openApi.getPaths().forEach((url, path) -> path.readOperations().forEach(op -> {
                boolean booking = url.startsWith("/api/bookings");
                boolean secured = op.getSecurity() == null || !op.getSecurity().isEmpty();
                addError(op, "400", "Invalid request or validation failed");
                if (secured) {
                    addError(op, "401", "Missing, invalid or expired access token");
                    addError(op, "403", "Your role is not allowed to use this endpoint");
                }
                // Every 4xx gets its error body. Always overwrite: springdoc fills @ApiResponse codes
                // declared on the controller (404, 409 …) with the method's success type.
                op.getResponses().forEach((code, response) -> {
                    if (!code.startsWith("4")) return;
                    boolean bookingHandler = booking && BOOKING_HANDLER_CODES.contains(code);
                    response.setContent(errorContent(bookingHandler ? BOOKING_ERROR_SCHEMA : ERROR_SCHEMA));
                });
            }));
        };
    }

    private static void addError(Operation op, String code, String description) {
        ApiResponses responses = op.getResponses();
        if (responses != null && !responses.containsKey(code)) {
            responses.addApiResponse(code, new ApiResponse().description(description));
        }
    }

    private static Content errorContent(String schemaName) {
        return new Content().addMediaType("application/json",
                new MediaType().schema(new Schema<>().$ref("#/components/schemas/" + schemaName)));
    }
}
