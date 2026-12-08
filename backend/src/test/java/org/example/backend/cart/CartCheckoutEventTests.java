package org.example.backend.cart;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.example.backend.cart.entity.Cart;
import org.example.backend.cart.entity.CartItem;
import org.example.backend.cart.repository.CartItemRepository;
import org.example.backend.cart.repository.CartRepository;
import org.example.backend.cart.service.CartService;
import org.example.backend.inventory.service.StockGuardService;
import org.example.backend.kitchen.service.KitchenService;
import org.example.backend.menu.MenuItemRepository;
import org.example.backend.notification.NotificationEvents.OrderPlacedEvent;
import org.example.backend.user.User;
import org.example.backend.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

/** Checkout announces the new order so the "order received" mail goes out after commit. No database. */
class CartCheckoutEventTests {

    private static final String EMAIL = "c@x.com";
    private static final Long ORDER_ID = 50L;

    private final CartRepository carts = mock(CartRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final StockGuardService stockGuard = mock(StockGuardService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final Cart cart = new Cart(3L, "TAKEAWAY");
    private CartService service;

    @BeforeEach
    void setUp() {
        service = new CartService(carts, mock(CartItemRepository.class), mock(MenuItemRepository.class), users,
                jdbc, mock(KitchenService.class), stockGuard, events);

        User user = mock(User.class);
        when(user.getId()).thenReturn(3L);
        when(user.getIsActive()).thenReturn(true);
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(carts.findByCustomerIdAndStatus(3L, "ACTIVE")).thenReturn(Optional.of(cart));
        when(carts.checkoutCart(any(), any(), any(), any())).thenReturn(ORDER_ID);
        when(jdbc.queryForList(startsWith("SELECT order_code"), eq(ORDER_ID))).thenReturn(List.of(Map.of(
                "order_code", "ORD-20261210-0007", "order_type", "TAKEAWAY", "status", "PENDING",
                "total_amount", new BigDecimal("64800"))));
    }

    @Test
    void checkoutPublishesOrderPlacedEvent() {
        cart.getItems().add(mock(CartItem.class));

        service.checkout(EMAIL, null);

        verify(events).publishEvent(new OrderPlacedEvent(ORDER_ID));
    }

    @Test
    void emptyCartPublishesNothing() {
        assertThrows(ResponseStatusException.class, () -> service.checkout(EMAIL, null));
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void stockShortagePublishesNothing() {
        cart.getItems().add(mock(CartItem.class));
        org.mockito.Mockito.doThrow(new ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "Out of stock"))
                .when(stockGuard).consumeForOrderItems(any(), any());

        assertThrows(ResponseStatusException.class, () -> service.checkout(EMAIL, null));
        verify(events, never()).publishEvent(any(Object.class));
    }
}
