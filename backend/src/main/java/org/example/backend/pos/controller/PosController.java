package org.example.backend.pos.controller;

import org.example.backend.pos.dto.*;
import org.example.backend.pos.service.PosService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/pos")
@CrossOrigin(origins = "*")
public class PosController {

    private final PosService posService;

    public PosController(PosService posService) {
        this.posService = posService;
    }

    @GetMapping("/tables")
    public List<TableDto> getTables() {
        return posService.getTables();
    }

    @PatchMapping("/tables/{id}/status")
    public List<TableDto> updateTableStatus(
            @PathVariable Long id,
            @RequestBody TableStatusRequest request
    ) {
        return posService.updateTableStatus(id, request.status());
    }

    @GetMapping("/reservations")
    public List<ReservationDto> getReservations() {
        return posService.getReservations();
    }

    @PostMapping("/reservations/{id}/seat")
    public SeatReservationResponse seatReservation(
            @PathVariable Long id,
            @RequestBody SeatReservationRequest request
    ) {
        return posService.seatReservation(id, request.tableNumber());
    }

    @GetMapping("/orders/unpaid")
    public List<UnpaidOrderDto> getUnpaidOrders() {
        return posService.getUnpaidOrders();
    }

    @PostMapping("/orders/{id}/pay")
    public PayOrderResponse payOrder(
            @PathVariable Long id,
            @RequestBody PaymentRequest request
    ) {
        return posService.payOrder(id, request.paymentMethod());
    }
}
