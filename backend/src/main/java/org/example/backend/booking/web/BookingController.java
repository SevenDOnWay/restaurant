package org.example.backend.booking.web;

import jakarta.validation.Valid;
import org.example.backend.booking.dto.CreateDeliveryOrderRequest;
import org.example.backend.booking.dto.CreateTableReservationRequest;
import org.example.backend.booking.dto.DeliveryOrderResponse;
import org.example.backend.booking.dto.TableReservationResponse;
import org.example.backend.booking.service.BookingService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;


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
            @Valid @RequestBody CreateTableReservationRequest request) {
        return TableReservationResponse.from(bookingService.createTableReservation(request));
    }

    @PostMapping("/delivery")
    @ResponseStatus(HttpStatus.CREATED)
    public DeliveryOrderResponse createDeliveryOrder(
            @Valid @RequestBody CreateDeliveryOrderRequest request) {
        return DeliveryOrderResponse.from(bookingService.createDeliveryOrder(request));
    }

}
