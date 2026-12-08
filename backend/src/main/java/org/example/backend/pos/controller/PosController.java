
package org.example.backend.pos.controller;

import org.example.backend.pos.dto.*;
import org.example.backend.pos.service.PosService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "POS", description = "Cashier point of sale: tables, reservations, dine-in orders, payment. CASHIER, MANAGER, ADMIN.")
@RestController
@RequestMapping("/api/pos")
@CrossOrigin(origins = "*")
public class PosController {

    private final PosService posService;

    public PosController(PosService posService) {
        this.posService = posService;
    }

    @Operation(summary = "Table map", description = "All tables with live status and the open order, if any.")
    @GetMapping("/tables")
    public List<TableDto> getTables() {
        return posService.getTables();
    }

    @Operation(summary = "Set table status", description = "AVAILABLE, OCCUPIED or RESERVED; any other value sets OUT_OF_SERVICE. Returns all tables.")
    @PatchMapping("/tables/{id}/status")
    public List<TableDto> updateTableStatus(
            @PathVariable Long id,
            @RequestBody TableStatusRequest request) {
        return posService.updateTableStatus(id, request.status());
    }

    @Operation(summary = "List reservations", description = "All reservations, by start time.")
    @GetMapping("/reservations")
    public List<ReservationDto> getReservations() {
        return posService.getReservations();
    }

    @Operation(summary = "Seat a reservation", description = "Assigns the reservation to a table and marks it occupied.")
    @PostMapping("/reservations/{id}/seat")
    public SeatReservationResponse seatReservation(
            @PathVariable Long id,
            @RequestBody SeatReservationRequest request) {
        return posService.seatReservation(id, request.tableNumber());
    }

    @Operation(summary = "Unpaid orders", description = "Open orders with items, totals, status and a cancellable flag.")
    @GetMapping("/orders/unpaid")
    public List<UnpaidOrderDto> getUnpaidOrders() {
        return posService.getUnpaidOrders();
    }

    @Operation(summary = "Open or extend a table order", description = "Opens a dine-in order for the table, or adds dishes to its open order. Items go to the kitchen.")
    @ApiResponse(responseCode = "201", description = "Order saved")
    @ApiResponse(responseCode = "404", description = "Table or dish not found")
    @ApiResponse(responseCode = "409", description = "Table not usable or dish unavailable")
    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public TableOrderResponse createOrder(
            @Valid @RequestBody CreateOrderRequest request,
            Authentication authentication) {
        return posService.createOrder(request, authentication.getName());
    }

    @Operation(summary = "Settle the bill", description = "paymentMethod: CASH, CARD, BANK_TRANSFER or E_WALLET (default CASH). Optional customerEmail: where to email the receipt (default: the customer account email, if any). Completes the order and frees the table. Returns the refreshed unpaid orders and tables.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "Order not found")
    @ApiResponse(responseCode = "409", description = "Order is already closed")
    @PostMapping("/orders/{id}/pay")
    public PayOrderResponse payOrder(
            @PathVariable Long id,
            @Valid @RequestBody PaymentRequest request) {
        return posService.payOrder(
                id,
                request.paymentMethod(),
                request.amountReceived(),
                request.customerEmail()
        );
    }

    @Operation(summary = "Cancel an order", description = "Only while the kitchen has not started any item. Frees the table. Returns the refreshed unpaid orders and tables.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "Order not found")
    @ApiResponse(responseCode = "409", description = "The kitchen has started this order")
    @PostMapping("/orders/{id}/cancel")
    public PayOrderResponse cancelOrder(
        @PathVariable Long id,
        Authentication authentication
    ) {
        return posService.cancelOrder(id, authentication != null ? authentication.getName() : null);
    }
}
