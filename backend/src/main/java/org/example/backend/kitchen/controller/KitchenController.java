package org.example.backend.kitchen.controller;

import jakarta.servlet.http.HttpServletResponse;
import org.example.backend.kitchen.dto.KitchenTicketDto;
import org.example.backend.kitchen.service.KitchenService;
import org.example.backend.kitchen.service.KitchenSseService;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Kitchen", description = "Kitchen display: tickets and item progress. COOK, MANAGER, ADMIN.")
@RestController
@RequestMapping("/api/kitchen")
public class KitchenController {

    private final KitchenService kitchenService;
    private final KitchenSseService kitchenSseService;

    public KitchenController(KitchenService kitchenService, KitchenSseService kitchenSseService) {
        this.kitchenService = kitchenService;
        this.kitchenSseService = kitchenSseService;
    }

    @Operation(summary = "Open tickets", description = "Orders with items QUEUED, COOKING or READY.")
    @GetMapping("/tickets")
    public List<KitchenTicketDto> getTickets() {
        return kitchenService.getActiveTickets();
    }

    @Operation(summary = "Live ticket stream (SSE)", description = "text/event-stream that pushes the full ticket list on every change. Needs the Authorization header, so browsers read it with fetch rather than EventSource. Swagger UI cannot display a stream.")
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamTickets(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-cache");
        response.setHeader("X-Accel-Buffering", "no");
        return kitchenSseService.subscribe(kitchenService.getActiveTickets());
    }

    @Operation(summary = "Advance an item", description = "QUEUED -> COOKING -> READY. Returns all tickets.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "Order item not found")
    @ApiResponse(responseCode = "409", description = "The order was cancelled")
    @PatchMapping("/items/{itemId}/advance")
    public List<KitchenTicketDto> advanceItem(@PathVariable Long itemId, Authentication auth) {
        return kitchenService.advanceItemStatus(itemId, auth != null ? auth.getName() : null);
    }

    @Operation(summary = "Bump a ticket", description = "Marks every unfinished item of the order READY. Returns all tickets.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "Order not found")
    @ApiResponse(responseCode = "409", description = "The order was cancelled")
    @PostMapping("/tickets/{orderId}/bump")
    public List<KitchenTicketDto> bumpTicket(@PathVariable Long orderId, Authentication auth) {
        return kitchenService.bumpTicket(orderId, auth != null ? auth.getName() : null);
    }
}
