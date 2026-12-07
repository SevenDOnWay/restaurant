package org.example.backend.openapi;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

/**
 * Documentation-only shape of the error body built by
 * {@link org.example.backend.AppErrorController#buildErrorJson}. Not used at runtime.
 */
@Schema(name = "ApiError", description = "Error body returned by every /api endpoint")
public record ApiErrorDoc(
        @Schema(example = "CONFLICT", description = "HTTP status name")
        String code,
        @Schema(example = "The kitchen has started this order, so it can no longer be cancelled.")
        String message,
        @Schema(description = "Field name -> validation message; empty unless validation failed",
                example = "{\"email\": \"Email is not valid\"}")
        Map<String, String> fieldErrors,
        @Schema(example = "/api/pos/orders/12/cancel")
        String path,
        @Schema(example = "2026-12-07T08:15:30.123Z")
        String timestamp
) {}
