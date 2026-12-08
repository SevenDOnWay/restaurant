package org.example.backend.booking.web;

import jakarta.validation.Valid;
import org.example.backend.booking.dto.CreateDeliveryOrderRequest;
import org.example.backend.booking.dto.CreateTableReservationRequest;
import org.example.backend.booking.dto.DeliveryOrderResponse;
import org.example.backend.booking.dto.TableReservationResponse;
import org.example.backend.booking.service.BookingService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Bookings", description = "Table reservations and delivery requests. Public. Errors here use the shape {timestamp, status, message, errors}.")
@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @Operation(summary = "Reserve a table", description = "Public. When an access token is sent, the reservation is linked to that account.")
    @ApiResponse(responseCode = "201", description = "Reserved")
    @ApiResponse(responseCode = "409", description = "No table free for that time and area")
    @SecurityRequirements
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TableReservationResponse createTableReservation(
            @Valid @RequestBody CreateTableReservationRequest request,
            Authentication authentication) {
        String userEmail = (authentication != null && authentication.isAuthenticated()
                && !"anonymousUser".equals(authentication.getName()))
                ? authentication.getName()
                : null;
        return bookingService.createTableReservation(request, userEmail);
    }

    @Operation(summary = "My reservations", description = "Reservations of the logged-in user.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "401", description = "Not logged in")
    @GetMapping("/my")
    public List<TableReservationResponse> getMyReservations(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getName())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Please log in to view your reservations.");
        }
        return bookingService.getCustomerReservations(authentication.getName());
    }

    @Operation(summary = "Request a delivery", description = "Public delivery request with 1-30 product lines.")
    @ApiResponse(responseCode = "201", description = "Created")
    @SecurityRequirements
    @PostMapping("/delivery")
    @ResponseStatus(HttpStatus.CREATED)
    public DeliveryOrderResponse createDeliveryOrder(
            @Valid @RequestBody CreateDeliveryOrderRequest request) {
        return DeliveryOrderResponse.from(bookingService.createDeliveryOrder(request));
    }
}
