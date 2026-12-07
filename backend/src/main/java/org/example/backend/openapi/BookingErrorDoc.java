package org.example.backend.openapi;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

/**
 * Documentation-only shape of the 400/404 bodies built by
 * {@link org.example.backend.booking.web.BookingExceptionHandler} for /api/bookings.
 * Other booking errors (401, 409) go through the shared handler and use ApiError.
 */
@Schema(name = "BookingError", description = "Error body of /api/bookings validation (400) and not-found (404) errors")
public record BookingErrorDoc(
        @Schema(example = "2026-12-07T08:15:30.123Z")
        String timestamp,
        @Schema(example = "400")
        int status,
        @Schema(example = "Please check the booking information.")
        String message,
        @Schema(description = "Field name -> validation message; empty unless validation failed",
                example = "{\"date\": \"Reservation date cannot be in the past\"}")
        Map<String, String> errors
) {}
