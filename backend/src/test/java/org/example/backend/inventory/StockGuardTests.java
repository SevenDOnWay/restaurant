package org.example.backend.inventory;

import org.example.backend.BackendApplication;
import org.example.backend.cart.dto.CheckoutCartRequest;
import org.example.backend.cart.service.CartService;
import org.example.backend.kitchen.service.KitchenService;
import org.example.backend.pos.controller.PosController;
import org.example.backend.pos.dto.CreateOrderRequest;
import org.example.backend.pos.service.PosService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.example.backend.auth.ApiExceptionHandler;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Integration coverage for recipe stock checks, cooking deductions, and error responses. */
@SpringBootTest
@Transactional
class StockGuardTests {
    static { BackendApplication.loadDotenv(); }

    @Autowired JdbcTemplate jdbc;
    @Autowired PosService posService;
    @Autowired KitchenService kitchenService;
    @Autowired CartService cartService;

    private long categoryId, ingredientId, menuId, tableId, customerId;
    private String ingredientName, dishName, customerEmail;

    @BeforeEach
    void createFixture() {
        String unique = UUID.randomUUID().toString().substring(0, 8);
        ingredientName = "Test Beef " + unique;
        dishName = "Test Pho " + unique;
        categoryId = jdbc.queryForObject("INSERT INTO categories(name,slug) VALUES (?,?) RETURNING id",
                Long.class, "Stock Test " + unique, "stock-test-" + unique);
        ingredientId = jdbc.queryForObject("""
                INSERT INTO ingredients(name,sku,category,unit,stock_quantity,reorder_level,cost_per_unit)
                VALUES (?, ?, 'Meat & Poultry', 'kg', 1.00, 0.10, 1.00) RETURNING id
                """, Long.class, ingredientName, "STK-" + unique.toUpperCase());
        menuId = jdbc.queryForObject("""
                INSERT INTO menu_items(sku,name,category_id,price,cost_price)
                VALUES (?, ?, ?, 10.00, 1.00) RETURNING id
                """, Long.class, "TST-" + String.format("%03d", Math.floorMod(unique.hashCode(), 1000)), dishName, categoryId);
        jdbc.update("INSERT INTO menu_item_ingredients(menu_item_id,ingredient_id,quantity_required,unit) VALUES (?,?,0.600,'kg')",
                menuId, ingredientId);
        tableId = jdbc.queryForObject("INSERT INTO restaurant_tables(table_number,capacity) VALUES (?,4) RETURNING id",
                Long.class, "T" + String.format("%03d", Math.floorMod(unique.hashCode(), 1000)));

        jdbc.update("INSERT INTO roles(name,display_name,is_staff) VALUES ('CUSTOMER','Customer',false) ON CONFLICT (name) DO NOTHING");
        Long customerRole = jdbc.queryForObject("SELECT id FROM roles WHERE name='CUSTOMER'", Long.class);
        customerEmail = "stock." + unique + "@example.test";
        customerId = jdbc.queryForObject("""
                INSERT INTO users(role_id,username,email,password_hash,full_name)
                VALUES (?, ?, ?, '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', 'Stock Test Customer')
                RETURNING id
                """, Long.class, customerRole, "st" + unique.replace("-", ""), customerEmail);
    }

    @Test void enoughStockAllowsPosOrderWithoutDeduction() {
        BigDecimal before = stock();
        posService.createOrder(posRequest(menuId, 1), null);
        assertEquals(0, before.compareTo(stock()));
    }

    @Test void exceedingStockRejectsWholePosOrder() {
        jdbc.update("UPDATE ingredients SET stock_quantity=0.50 WHERE id=?", ingredientId);
        int count = jdbc.queryForObject("SELECT count(*) FROM orders", Integer.class);
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> posService.createOrder(posRequest(menuId, 1), null));
        assertEquals(409, error.getStatusCode().value());
        assertTrue(error.getReason().contains("Not enough " + ingredientName));
        assertEquals(count, jdbc.queryForObject("SELECT count(*) FROM orders", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM order_items WHERE menu_item_id=?", Integer.class, menuId));
    }

    @Test void queuedOrdersReserveStockForTheNextOrder() {
        BigDecimal before = stock();
        posService.createOrder(posRequest(menuId, 1), null);
        assertEquals(0, before.compareTo(stock()), "The first order reserves stock without deducting it");
        assertThrows(ResponseStatusException.class, () -> posService.createOrder(posRequest(menuId, 1), null));
    }

    @Test void startingCookingDeductsRecipeAndWritesUsageMovement() {
        long item = queuedItem(menuId, 1);
        kitchenService.advanceItemStatus(item, null);
        assertEquals(0, new BigDecimal("0.40").compareTo(stock()));
        assertEquals(1, usageCount(item));
    }

    @Test void secondAdvanceDoesNotDeductTwice() {
        long item = queuedItem(menuId, 1);
        kitchenService.advanceItemStatus(item, null);
        kitchenService.advanceItemStatus(item, null);
        assertEquals(0, new BigDecimal("0.40").compareTo(stock()));
        assertEquals(1, usageCount(item));
    }

    @Test void bumpDeductsQueuedItemsOnce() {
        long item = queuedItem(menuId, 1);
        long order = jdbc.queryForObject("SELECT order_id FROM order_items WHERE id=?", Long.class, item);
        kitchenService.bumpTicket(order, null);
        assertEquals(0, new BigDecimal("0.40").compareTo(stock()));
        assertEquals(1, usageCount(item));
        kitchenService.bumpTicket(order, null);
        assertEquals(1, usageCount(item));
    }

    @Test void manualStockReductionLeavesItemQueuedOnConflict() {
        long item = queuedItem(menuId, 1);
        jdbc.update("UPDATE ingredients SET stock_quantity=0.20 WHERE id=?", ingredientId);
        assertThrows(ResponseStatusException.class, () -> kitchenService.advanceItemStatus(item, null));
        assertEquals("QUEUED", jdbc.queryForObject("SELECT kitchen_status FROM order_items WHERE id=?", String.class, item));
        assertEquals(0, new BigDecimal("0.20").compareTo(stock()));
        assertEquals(0, usageCount(item));
    }

    @Test void dishWithoutRecipeCanBeOrderedAndCookedWithoutMovement() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        long noRecipe = jdbc.queryForObject("INSERT INTO menu_items(sku,name,category_id,price,cost_price) VALUES (?, ?, ?, 5, 1) RETURNING id",
                Long.class, "NR-" + String.format("%03d", Math.floorMod(suffix.hashCode(), 1000)), "No Recipe " + suffix, categoryId);
        posService.createOrder(posRequest(noRecipe, 1), null);
        long item = queuedItem(noRecipe, 1);
        kitchenService.advanceItemStatus(item, null);
        assertEquals(0, usageCount(item));
    }

    @Test void cartCheckoutUsesStockGuard() {
        jdbc.update("UPDATE ingredients SET stock_quantity=0.20 WHERE id=?", ingredientId);
        long cartId = jdbc.queryForObject("INSERT INTO carts(customer_id,order_type,status) VALUES (?, 'TAKEAWAY','ACTIVE') RETURNING id", Long.class, customerId);
        jdbc.update("INSERT INTO cart_items(cart_id,menu_item_id,quantity) VALUES (?,?,1)", cartId, menuId);
        assertThrows(ResponseStatusException.class,
                () -> cartService.checkout(customerEmail, new CheckoutCartRequest("Stock Test", "0912345678", "Test address")));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM orders WHERE customer_id=?", Integer.class, customerId));
    }

    @Test void gramRecipeQuantitiesConvertToKilogramInventoryUnits() {
        jdbc.update("UPDATE menu_item_ingredients SET quantity_required=150, unit='g' WHERE menu_item_id=? AND ingredient_id=?",
                menuId, ingredientId);
        posService.createOrder(posRequest(menuId, 1), null);
        assertEquals(0, new BigDecimal("1.00").compareTo(stock()), "Ordering must reserve, not deduct, 0.150 kg");
        long itemId = jdbc.queryForObject("SELECT id FROM order_items WHERE menu_item_id=? ORDER BY id DESC LIMIT 1", Long.class, menuId);
        kitchenService.advanceItemStatus(itemId, null);
        assertEquals(0, new BigDecimal("0.85").compareTo(stock()), "Cooking must deduct 150 g as 0.150 kg");
    }

    @Test void posControllerReturnsConflictCodeForStockFailure() throws Exception {
        PosService failingService = mock(PosService.class);
        when(failingService.createOrder(any(), any())).thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Not enough " + ingredientName));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new PosController(failingService))
                .setControllerAdvice(new ApiExceptionHandler()).build();
        mvc.perform(post("/api/pos/orders").principal(new UsernamePasswordAuthenticationToken("cashier@example.test", "x"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tableId\":1,\"guestCount\":1,\"items\":[{\"menuItemId\":1,\"quantity\":1}]}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONFLICT"));
    }

    private CreateOrderRequest posRequest(long itemId, int quantity) {
        return new CreateOrderRequest(tableId, 1, List.of(new CreateOrderRequest.Item(itemId, quantity)));
    }

    private long queuedItem(long itemId, int quantity) {
        String date = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String code = "ORD-" + date + "-" + String.format("%04d", Math.floorMod(UUID.randomUUID().hashCode(), 10000));
        long orderId = jdbc.queryForObject("""
                INSERT INTO orders(order_code,order_type,status,payment_status,table_id,guest_count)
                VALUES (?, 'DINE_IN','PENDING','UNPAID',?,1) RETURNING id
                """, Long.class, code, tableId);
        return jdbc.queryForObject("""
                INSERT INTO order_items(order_id,menu_item_id,quantity,unit_price)
                VALUES (?,?,?,10.00) RETURNING id
                """, Long.class, orderId, itemId, quantity);
    }

    private BigDecimal stock() {
        return jdbc.queryForObject("SELECT stock_quantity FROM ingredients WHERE id=?", BigDecimal.class, ingredientId);
    }

    private int usageCount(long itemId) {
        return jdbc.queryForObject("SELECT count(*) FROM inventory_transactions WHERE type='USAGE' AND note LIKE ?",
                Integer.class, "%item " + itemId);
    }
}
