package org.example.backend.kitchen;

import org.example.backend.BackendApplication;
import org.example.backend.cart.dto.AddCartItemRequest;
import org.example.backend.cart.dto.CheckoutCartRequest;
import org.example.backend.cart.dto.CheckoutResponse;
import org.example.backend.cart.service.CartService;
import org.example.backend.kitchen.dto.KitchenLineItemDto;
import org.example.backend.kitchen.dto.KitchenTicketDto;
import org.example.backend.kitchen.service.KitchenService;
import org.example.backend.kitchen.service.KitchenSseService;
import org.example.backend.menu.MenuItem;
import org.example.backend.menu.MenuItemRepository;
import org.example.backend.user.User;
import org.example.backend.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
public class KitchenControllerTests {

    static {
        BackendApplication.loadDotenv();
    }

    @Autowired
    private KitchenService kitchenService;

    @Autowired
    private KitchenSseService kitchenSseService;

    @Autowired
    private CartService cartService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MenuItemRepository menuItemRepository;

    @Test
    @Transactional
    void testKitchenLifecycleFromCheckoutToBumpAndSse() {
        List<User> customers = userRepository.findAll().stream()
                .filter(u -> u.getRoleEntity() != null && "CUSTOMER".equalsIgnoreCase(u.getRoleEntity().getName()))
                .toList();
        List<MenuItem> dishes = menuItemRepository.findAll().stream()
                .filter(m -> m.isActive() && m.isAvailable() && m.getDeletedAt() == null)
                .toList();

        if (customers.isEmpty() || dishes.isEmpty()) {
            return;
        }

        String customerEmail = customers.get(0).getEmail();
        cartService.clearCart(customerEmail);
        cartService.addItem(customerEmail, new AddCartItemRequest(dishes.get(0).getId(), (short) 1, "No onions"));
        CheckoutResponse checkout = cartService.checkout(
                customerEmail,
                new CheckoutCartRequest("Kitchen Test", "0912345678", "123 Le Loi, Q1")
        );

        // 1. Order should immediately appear in active KDS queue
        List<KitchenTicketDto> tickets = kitchenService.getActiveTickets();
        KitchenTicketDto ticket = tickets.stream()
                .filter(t -> String.valueOf(checkout.orderId()).equals(t.orderId()))
                .findFirst()
                .orElse(null);

        assertNotNull(ticket, "Checked-out order must appear in active kitchen queue");
        assertEquals("DELIVERY", ticket.orderType());
        assertFalse(ticket.items().isEmpty());

        KitchenLineItemDto lineItem = ticket.items().get(0);
        assertEquals("QUEUED", lineItem.status());

        // 2. SSE subscribe & broadcast work cleanly
        SseEmitter emitter = kitchenSseService.subscribe(tickets);
        assertNotNull(emitter);
        kitchenSseService.broadcast(tickets);

        // 3. Advance QUEUED -> COOKING -> READY
        Long itemId = Long.valueOf(lineItem.id());
        List<KitchenTicketDto> afterCooking = kitchenService.advanceItemStatus(itemId, null);
        KitchenLineItemDto cookingItem = afterCooking.stream()
                .filter(t -> t.orderId().equals(ticket.orderId()))
                .findFirst().orElseThrow()
                .items().get(0);
        assertEquals("COOKING", cookingItem.status());

        List<KitchenTicketDto> afterReady = kitchenService.advanceItemStatus(itemId, null);
        KitchenLineItemDto readyItem = afterReady.stream()
                .filter(t -> t.orderId().equals(ticket.orderId()))
                .findFirst().orElseThrow()
                .items().get(0);
        assertEquals("READY", readyItem.status());

        // 4. Bump ticket (all READY -> SERVED), removing it from active queue
        List<KitchenTicketDto> afterBump = kitchenService.bumpTicket(checkout.orderId(), null);
        boolean stillInActiveQueue = afterBump.stream()
                .anyMatch(t -> t.orderId().equals(ticket.orderId()));
        assertFalse(stillInActiveQueue, "Bumped READY ticket must transition to SERVED and leave active queue");
    }
}
