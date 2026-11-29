package org.example.backend;

import org.example.backend.cart.dto.AddCartItemRequest;
import org.example.backend.cart.dto.CartResponse;
import org.example.backend.cart.dto.CheckoutCartRequest;
import org.example.backend.cart.dto.CheckoutResponse;
import org.example.backend.cart.entity.CartItem;
import org.example.backend.cart.entity.CartItemId;
import org.example.backend.cart.repository.CartItemRepository;
import org.example.backend.cart.service.CartService;
import org.example.backend.menu.MenuItem;
import org.example.backend.menu.MenuItemRepository;
import org.example.backend.user.User;
import org.example.backend.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
public class CartServiceIntegrationTest {

    static {
        BackendApplication.loadDotenv();
    }

    @Autowired
    private CartService cartService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MenuItemRepository menuItemRepository;

    @Autowired
    private CartItemRepository cartItemRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("ALTER TABLE menu_items ADD COLUMN IF NOT EXISTS advance_order_hours SMALLINT NOT NULL DEFAULT 0;");
        jdbcTemplate.execute("""
            CREATE OR REPLACE FUNCTION fn_checkout_cart(
                p_cart_id          BIGINT,
                p_recipient_name   VARCHAR DEFAULT NULL,
                p_recipient_phone  VARCHAR DEFAULT NULL,
                p_delivery_address VARCHAR DEFAULT NULL
            ) RETURNS BIGINT LANGUAGE plpgsql AS $$
            DECLARE
                v_cart       carts%ROWTYPE;
                v_items      INTEGER;
                v_blocked    TEXT;
                v_prefix     TEXT;
                v_seq        INTEGER;
                v_order_id   BIGINT;
                v_name       VARCHAR(100);
                v_phone      VARCHAR(15);
                v_address    VARCHAR(255);
            BEGIN
                SELECT * INTO v_cart FROM carts WHERE id = p_cart_id FOR UPDATE;
                IF NOT FOUND THEN
                    RAISE EXCEPTION 'Cart % does not exist', p_cart_id USING ERRCODE = 'no_data_found';
                ELSIF v_cart.status <> 'ACTIVE' THEN
                    RAISE EXCEPTION 'Cart % is already %', p_cart_id, v_cart.status USING ERRCODE = 'check_violation';
                END IF;

                SELECT count(*) INTO v_items FROM cart_items WHERE cart_id = p_cart_id;
                IF v_items = 0 THEN
                    RAISE EXCEPTION 'Cart % is empty', p_cart_id USING ERRCODE = 'check_violation';
                END IF;

                SELECT string_agg('"' || m.name || '"', ', ' ORDER BY m.name) INTO v_blocked
                  FROM cart_items ci JOIN menu_items m ON m.id = ci.menu_item_id
                 WHERE ci.cart_id = p_cart_id AND NOT (m.is_active AND m.is_available);
                IF v_blocked IS NOT NULL THEN
                    RAISE EXCEPTION 'Not available any more: % — remove them from the cart first', v_blocked
                          USING ERRCODE = 'check_violation';
                END IF;

                IF v_cart.order_type = 'DELIVERY' THEN
                    SELECT coalesce(p_recipient_name, u.full_name),
                           coalesce(p_recipient_phone, u.phone),
                           coalesce(p_delivery_address, cp.default_address)
                      INTO v_name, v_phone, v_address
                      FROM users u LEFT JOIN customer_profiles cp ON cp.user_id = u.id
                     WHERE u.id = v_cart.customer_id;

                    IF v_address IS NULL OR v_phone IS NULL THEN
                        RAISE EXCEPTION 'A delivery address and phone number are required for delivery'
                              USING ERRCODE = 'not_null_violation';
                    END IF;
                END IF;

                v_prefix := 'ORD-' || to_char(now() AT TIME ZONE 'Asia/Ho_Chi_Minh', 'YYYYMMDD') || '-';
                PERFORM pg_advisory_xact_lock(hashtext(v_prefix));
                SELECT coalesce(max(substr(order_code, 14)::INTEGER), 0) + 1 INTO v_seq
                  FROM orders WHERE order_code LIKE v_prefix || '%';

                INSERT INTO orders (order_code, order_type, status, customer_id, note, ordered_at, created_by, updated_by)
                VALUES (v_prefix || lpad(v_seq::TEXT, 4, '0'), v_cart.order_type, 'PENDING', v_cart.customer_id,
                        v_cart.note, now(), v_cart.customer_id, v_cart.customer_id)
                RETURNING id INTO v_order_id;

                IF v_cart.order_type = 'DELIVERY' THEN
                    INSERT INTO order_deliveries (order_id, recipient_name, recipient_phone, delivery_address, created_by, updated_by)
                    VALUES (v_order_id, v_name, v_phone, v_address, v_cart.customer_id, v_cart.customer_id);
                END IF;

                INSERT INTO order_items (order_id, menu_item_id, quantity, note, created_by, updated_by)
                SELECT v_order_id, ci.menu_item_id, ci.quantity, ci.note, v_cart.customer_id, v_cart.customer_id
                  FROM cart_items ci
                 WHERE ci.cart_id = p_cart_id
                 ORDER BY ci.added_at;

                UPDATE carts
                   SET status = 'CHECKED_OUT', order_id = v_order_id, checked_out_at = greatest(clock_timestamp(), created_at), updated_by = v_cart.customer_id
                 WHERE id = p_cart_id;

                RETURN v_order_id;
            END;
            $$;
        """);
    }

    @Test
    @Transactional
    void testCartOperationsAndCheckout() {
        // Find a customer user
        List<User> customers = userRepository.findAll().stream()
                .filter(u -> u.getRoleEntity() != null && "CUSTOMER".equalsIgnoreCase(u.getRoleEntity().getName()))
                .toList();

        if (customers.isEmpty()) {
            System.out.println("No customer found for test, skipping live customer assertion.");
            return;
        }

        User customer = customers.get(0);
        String email = customer.getEmail();

        // 1. Get or create active cart
        CartResponse cart = cartService.getMyCart(email);
        assertNotNull(cart);
        assertEquals("ACTIVE", cart.status());

        // 2. Find an active dish
        List<MenuItem> dishes = menuItemRepository.findAll().stream()
                .filter(m -> m.isActive() && m.isAvailable() && m.getDeletedAt() == null)
                .toList();

        if (dishes.isEmpty()) {
            System.out.println("No active dishes found, skipping item add assertion.");
            return;
        }

        MenuItem dish = dishes.get(0);

        // 3. Clear cart first to have a clean state
        cartService.clearCart(email);

        // 4. Add item to cart
        CartResponse afterAdd = cartService.addItem(email, new AddCartItemRequest(dish.getId(), (short) 2, "Extra crispy"));
        assertNotNull(afterAdd);
        assertEquals(1, afterAdd.lineCount());
        assertEquals(2, afterAdd.itemCount());
        assertFalse(afterAdd.items().isEmpty());
        assertEquals(dish.getId(), afterAdd.items().get(0).menuItemId());
        assertEquals("Extra crispy", afterAdd.items().get(0).note());

        // 4b. Test removeItem - does it really delete from database?
        cartService.removeItem(email, dish.getId());
        CartItemId checkItemId = new CartItemId(afterAdd.cartId(), dish.getId());
        Integer dbCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM cart_items WHERE cart_id = ? AND menu_item_id = ?",
                Integer.class,
                afterAdd.cartId(), dish.getId()
        );
        System.out.println("DEBUG: Direct SQL count in cart_items table after removeItem = " + dbCount);
        assertEquals(0, dbCount, "Direct SQL count in cart_items must be 0 after removeItem!");

        // Re-add item for checkout test
        afterAdd = cartService.addItem(email, new AddCartItemRequest(dish.getId(), (short) 2, "Extra crispy"));
        assertEquals(1, afterAdd.lineCount());

        // 5. Test checkout with fn_checkout_cart
        CheckoutCartRequest checkoutReq = new CheckoutCartRequest(
                "Test Customer",
                "0912345678",
                "123 Nguyen Hue, Ben Nghe, Quan 1, TP.HCM"
        );

        CheckoutResponse checkoutRes = cartService.checkout(email, checkoutReq);
        assertNotNull(checkoutRes);
        assertNotNull(checkoutRes.orderId());
        assertNotNull(checkoutRes.orderCode());
        assertTrue(checkoutRes.orderCode().startsWith("ORD-"), "Order code must start with ORD-: " + checkoutRes.orderCode());

        System.out.println("=========================================");
        System.out.println("Cart Checkout via fn_checkout_cart SUCCESS!");
        System.out.println("Created Order ID: " + checkoutRes.orderId());
        System.out.println("Order Code: " + checkoutRes.orderCode());
        System.out.println("Total Amount: " + checkoutRes.totalAmount());
        System.out.println("=========================================");
    }
}
