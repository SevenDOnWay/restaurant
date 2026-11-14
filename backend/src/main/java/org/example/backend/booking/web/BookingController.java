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

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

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

    @GetMapping("/my")
    public List<TableReservationResponse> getMyReservations(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getName())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Please log in to view your reservations.");
        }
        return bookingService.getCustomerReservations(authentication.getName());
    }

    @PostMapping("/delivery")
    @ResponseStatus(HttpStatus.CREATED)
    public DeliveryOrderResponse createDeliveryOrder(
            @Valid @RequestBody CreateDeliveryOrderRequest request) {
        return DeliveryOrderResponse.from(bookingService.createDeliveryOrder(request));
    }
}
