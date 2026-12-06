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

@RestController
@RequestMapping("/api/kitchen")
public class KitchenController {

    private final KitchenService kitchenService;
    private final KitchenSseService kitchenSseService;

    public KitchenController(KitchenService kitchenService, KitchenSseService kitchenSseService) {
        this.kitchenService = kitchenService;
        this.kitchenSseService = kitchenSseService;
    }

    @GetMapping("/tickets")
    public List<KitchenTicketDto> getTickets() {
        return kitchenService.getActiveTickets();
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamTickets(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-cache");
        response.setHeader("X-Accel-Buffering", "no");
        return kitchenSseService.subscribe(kitchenService.getActiveTickets());
    }

    @PatchMapping("/items/{itemId}/advance")
    public List<KitchenTicketDto> advanceItem(@PathVariable Long itemId, Authentication auth) {
        return kitchenService.advanceItemStatus(itemId, auth != null ? auth.getName() : null);
    }

    @PostMapping("/tickets/{orderId}/bump")
    public List<KitchenTicketDto> bumpTicket(@PathVariable Long orderId, Authentication auth) {
        return kitchenService.bumpTicket(orderId, auth != null ? auth.getName() : null);
    }
}
