package org.example.backend.inventory;

import org.example.backend.BackendApplication;
import org.example.backend.auth.ApiExceptionHandler;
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
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Stock moves when an order is placed and comes back when it is cancelled; the kitchen never
 * touches it. Each test runs in one rolled-back transaction (locking is covered by
 * {@link StockGuardConcurrencyTests}). Needs database/migrations/2026-12-08_stock_at_order_placement.sql.
 */
@SpringBootTest
@Transactional
class StockGuardTests {
    static { BackendApplication.loadDotenv(); }

    /** chk_tables_number allows T00-T999; seed data uses two digits, tests take a free three-digit one. */
    static final String FREE_TABLE_NUMBER = "(SELECT 'T' || n FROM generate_series(100, 999) n WHERE NOT EXISTS (SELECT 1 FROM restaurant_tables WHERE table_number = 'T' || n) ORDER BY random() LIMIT 1)";

    @Autowired JdbcTemplate jdbc;
    @Autowired PosService posService;
    @Autowired KitchenService kitchenService;
    @Autowired CartService cartService;

    private long categoryId, ingredientId, menuId, tableId, customerId;
    private String ingredientName, dishName, customerEmail, unique;

    @BeforeEach
    void createFixture() {
        unique = UUID.randomUUID().toString().substring(0, 8);
        ingredientName = "Test Beef " + unique;
        dishName = "Test Pho " + unique;
        categoryId = jdbc.queryForObject("INSERT INTO categories(name,slug) VALUES (?,?) RETURNING id",
                Long.class, "Stock Test " + unique, "stock-test-" + unique);
        ingredientId = ingredient(ingredientName, "kg", "1.000");
        menuId = dish(dishName);
        recipe(menuId, ingredientId, "0.600", "kg", false);
        tableId = jdbc.queryForObject("INSERT INTO restaurant_tables(table_number,capacity) VALUES (" + FREE_TABLE_NUMBER + ",4) RETURNING id",
                Long.class);

        jdbc.update("INSERT INTO roles(name,display_name,is_staff) VALUES ('CUSTOMER','Customer',false) ON CONFLICT (name) DO NOTHING");
        Long customerRole = jdbc.queryForObject("SELECT id FROM roles WHERE name='CUSTOMER'", Long.class);
        customerEmail = "stock." + unique + "@example.test";
        customerId = jdbc.queryForObject("""
                INSERT INTO users(role_id,username,email,password_hash,full_name)
                VALUES (?, ?, ?, '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', 'Stock Test Customer')
                RETURNING id
                """, Long.class, customerRole, "st" + unique.replace("-", ""), customerEmail);
    }

    // ---- placing orders -------------------------------------------------------------------

    @Test void placingAnOrderDeductsStockAndLinksTheUsageToTheItem() {
        long orderId = placePos(menuId, 1);
        assertStock("0.400");
        long itemId = itemOf(orderId);
        assertEquals(1, movements("USAGE", itemId));
        assertEquals(0, new BigDecimal("-0.600").compareTo(jdbc.queryForObject(
                "SELECT quantity_change FROM inventory_transactions WHERE order_item_id=? AND type='USAGE'",
                BigDecimal.class, itemId)));
    }

    @Test void exceedingStockRejectsThePosOrder() {
        // That nothing of the rejected order is saved is checked with real commits in StockGuardConcurrencyTests
        jdbc.update("UPDATE ingredients SET stock_quantity=0.500 WHERE id=?", ingredientId);
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> placePos(menuId, 1));
        assertEquals(409, error.getStatusCode().value());
        assertTrue(error.getReason().contains("Not enough " + ingredientName + " for \"" + dishName + "\""), error.getReason());
        assertTrue(error.getReason().contains("need 0.60 kg, available 0.50 kg"), error.getReason());
        assertStock("0.500");
    }

    @Test void quantitiesAcrossOneOrderAddUp() {
        // 2 portions need 1.2 kg but only 1.0 kg is in stock
        assertThrows(ResponseStatusException.class, () -> placePos(menuId, 2));
        assertStock("1.000");
    }

    @Test void theNextOrderSeesStockTheFirstOrderTook() {
        placePos(menuId, 1);
        assertThrows(ResponseStatusException.class, () -> placePos(menuId, 1));
        assertStock("0.400");
    }

    @Test void addingDishesToAnOpenTableOrderDeductsOnlyTheNewDishes() {
        jdbc.update("UPDATE ingredients SET stock_quantity=2.000 WHERE id=?", ingredientId);
        long first = placePos(menuId, 1);
        long second = placePos(menuId, 1);
        assertEquals(first, second, "Same table, same open order");
        assertStock("0.800");
        assertEquals(2, jdbc.queryForObject(
                "SELECT count(*) FROM inventory_transactions WHERE ingredient_id=? AND type='USAGE'", Integer.class, ingredientId));
    }

    @Test void optionalIngredientsAreNeitherCheckedNorDeducted() {
        long herbs = ingredient("Test Herbs " + unique, "bunch", "0.000");
        recipe(menuId, herbs, "0.500", "bunch", true);
        long orderId = placePos(menuId, 1);
        assertEquals(0, jdbc.queryForObject(
                "SELECT count(*) FROM inventory_transactions WHERE ingredient_id=?", Integer.class, herbs));
        assertEquals(1, movements("USAGE", itemOf(orderId)));
    }

    @Test void gramAmountsBelowOneHundredthOfAKilogramAreKept() {
        jdbc.update("UPDATE ingredients SET stock_quantity=10.000 WHERE id=?", ingredientId);
        jdbc.update("UPDATE menu_item_ingredients SET quantity_required=5, unit='g' WHERE menu_item_id=? AND ingredient_id=?",
                menuId, ingredientId);
        placePos(menuId, 1);
        assertStock("9.995");
    }

    @Test void gramRecipeQuantitiesConvertToKilogramStock() {
        jdbc.update("UPDATE menu_item_ingredients SET quantity_required=150, unit='g' WHERE menu_item_id=? AND ingredient_id=?",
                menuId, ingredientId);
        placePos(menuId, 1);
        assertStock("0.850");
    }

    @Test void dishWithoutRecipeCanBeOrderedWithoutMovement() {
        long noRecipe = dish("No Recipe " + unique);
        long orderId = placePos(noRecipe, 1);
        assertEquals(0, movements("USAGE", itemOf(orderId)));
    }

    @Test void cartCheckoutDeductsStock() {
        long cartId = cart(menuId, 1);
        cartService.checkout(customerEmail, new CheckoutCartRequest("Stock Test", "0912345678", "Test address"));
        assertStock("0.400");
        long orderId = jdbc.queryForObject("SELECT order_id FROM carts WHERE id=?", Long.class, cartId);
        assertEquals(1, movements("USAGE", itemOf(orderId)));
    }

    @Test void cartCheckoutIsRejectedWhenStockIsShort() {
        jdbc.update("UPDATE ingredients SET stock_quantity=0.200 WHERE id=?", ingredientId);
        cart(menuId, 1);
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> cartService.checkout(customerEmail, new CheckoutCartRequest("Stock Test", "0912345678", "Test address")));
        assertEquals(409, error.getStatusCode().value());
        assertStock("0.200");
    }

    // ---- after placing --------------------------------------------------------------------

    @Test void theKitchenNeverMovesStock() {
        long orderId = placePos(menuId, 1);
        long itemId = itemOf(orderId);
        kitchenService.advanceItemStatus(itemId, null);   // QUEUED -> COOKING
        kitchenService.advanceItemStatus(itemId, null);   // COOKING -> READY
        kitchenService.bumpTicket(orderId, null);         // READY -> SERVED
        assertStock("0.400");
        assertEquals(1, movements("USAGE", itemId));
    }

    @Test void theKitchenCanStartAnItemEvenAfterStockRanOut() {
        long orderId = placePos(menuId, 1);
        jdbc.update("UPDATE ingredients SET stock_quantity=0 WHERE id=?", ingredientId);
        kitchenService.advanceItemStatus(itemOf(orderId), null);
        assertEquals("COOKING", jdbc.queryForObject("SELECT kitchen_status FROM order_items WHERE order_id=?", String.class, orderId));
    }

    @Test void anOrderPaidBeforeCookingHoldsNoPhantomStock() {
        long orderId = placePos(menuId, 1);
        // Closed the way payOrder closes it (payOrder itself is not used: see chk_payments_status)
        jdbc.update("UPDATE orders SET payment_status='PAID', status='COMPLETED', completed_at=NOW() WHERE id=?", orderId);
        jdbc.update("UPDATE restaurant_tables SET status='AVAILABLE' WHERE id=?", tableId);
        assertEquals("QUEUED", jdbc.queryForObject("SELECT kitchen_status FROM order_items WHERE order_id=?", String.class, orderId));
        assertStock("0.400");
        jdbc.update("UPDATE ingredients SET stock_quantity=stock_quantity+0.600 WHERE id=?", ingredientId);
        placePos(menuId, 1);  // 1.0 kg in stock again: the paid order must not still be holding 0.6 kg
        assertStock("0.400");
    }

    @Test void cancellingAnOrderGivesItsStockBack() {
        long orderId = placePos(menuId, 1);
        long itemId = itemOf(orderId);
        posService.cancelOrder(orderId, null);
        assertStock("1.000");
        assertEquals(1, movements("RETURN", itemId));
        assertEquals(0, new BigDecimal("1.000").compareTo(jdbc.queryForObject(
                "SELECT quantity_after FROM inventory_transactions WHERE order_item_id=? AND type='RETURN'",
                BigDecimal.class, itemId)));
    }

    @Test void cancellingAnOrderPlacedBeforeTheMigrationReturnsNothing() {
        // An item with no USAGE row (placed before stock moved at placement) holds no stock
        long orderId = placePos(dish("Legacy " + unique), 1);
        jdbc.update("INSERT INTO order_items(order_id,menu_item_id,quantity,unit_price) VALUES (?,?,1,10.00)", orderId, menuId);
        posService.cancelOrder(orderId, null);
        assertStock("1.000");
        assertEquals(0, jdbc.queryForObject(
                "SELECT count(*) FROM inventory_transactions WHERE ingredient_id=?", Integer.class, ingredientId));
    }

    // ---- recipe unit rules (database triggers) --------------------------------------------

    @Test void recipeUnitThatCannotConvertIsRejected() {
        long paper = ingredient("Test Paper " + unique, "pcs", "100.000");
        DataAccessException error = assertThrows(DataAccessException.class, () -> recipe(menuId, paper, "10", "g", false));
        assertTrue(error.getMessage().contains("cannot be converted"), error.getMessage());
    }

    @Test void recipeAmountBelowTheSmallestStockAmountIsRejected() {
        jdbc.update("DELETE FROM menu_item_ingredients WHERE menu_item_id=?", menuId);
        assertThrows(DataAccessException.class, () -> recipe(menuId, ingredientId, "0.5", "g", false));
    }

    @Test void ingredientUnitCannotChangeToOneItsRecipesCannotUse() {
        DataAccessException error = assertThrows(DataAccessException.class,
                () -> jdbc.update("UPDATE ingredients SET unit='pcs' WHERE id=?", ingredientId));
        assertTrue(error.getMessage().contains("Cannot change"), error.getMessage());
    }

    @Test void ingredientUnitCanChangeBetweenConvertibleUnits() {
        jdbc.update("UPDATE ingredients SET unit='g', stock_quantity=1000 WHERE id=?", ingredientId);
        placePos(menuId, 1);  // 0.6 kg recipe line against gram stock
        assertStock("400.000");
    }

    // ---- HTTP -----------------------------------------------------------------------------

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

    // ---- helpers --------------------------------------------------------------------------

    private long placePos(long menuItemId, int quantity) {
        return Long.parseLong(posService.createOrder(
                new CreateOrderRequest(tableId, 1, List.of(new CreateOrderRequest.Item(menuItemId, quantity))), null).orderId());
    }

    private long cart(long menuItemId, int quantity) {
        long cartId = jdbc.queryForObject("INSERT INTO carts(customer_id,order_type,status) VALUES (?, 'TAKEAWAY','ACTIVE') RETURNING id",
                Long.class, customerId);
        jdbc.update("INSERT INTO cart_items(cart_id,menu_item_id,quantity) VALUES (?,?,?)", cartId, menuItemId, quantity);
        return cartId;
    }

    private long ingredient(String name, String unit, String stock) {
        return jdbc.queryForObject("""
                INSERT INTO ingredients(name,sku,category,unit,stock_quantity,reorder_level,cost_per_unit)
                VALUES (?, ?, 'Test', ?, ?::numeric, 0, 1.00) RETURNING id
                """, Long.class, name, "STK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(), unit, stock);
    }

    private long dish(String name) {
        return jdbc.queryForObject("""
                INSERT INTO menu_items(sku,name,category_id,price,cost_price)
                VALUES (?, ?, ?, 10.00, 1.00) RETURNING id
                """, Long.class, "ZZ-" + ThreadLocalRandom.current().nextInt(1000, 10000), name, categoryId);
    }

    private void recipe(long menuItemId, long ingredient, String quantity, String unit, boolean optional) {
        jdbc.update("INSERT INTO menu_item_ingredients(menu_item_id,ingredient_id,quantity_required,unit,is_optional) VALUES (?,?,?::numeric,?,?)",
                menuItemId, ingredient, quantity, unit, optional);
    }

    private long itemOf(long orderId) {
        return jdbc.queryForObject("SELECT id FROM order_items WHERE order_id=? ORDER BY id LIMIT 1", Long.class, orderId);
    }

    private int movements(String type, long orderItemId) {
        return jdbc.queryForObject("SELECT count(*) FROM inventory_transactions WHERE type=? AND order_item_id=?",
                Integer.class, type, orderItemId);
    }

    private void assertStock(String expected) {
        BigDecimal actual = jdbc.queryForObject("SELECT stock_quantity FROM ingredients WHERE id=?", BigDecimal.class, ingredientId);
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "stock is " + actual);
    }
}
