package org.example.backend.inventory;

import org.example.backend.BackendApplication;
import org.example.backend.cart.dto.CheckoutCartRequest;
import org.example.backend.cart.service.CartService;
import org.example.backend.pos.dto.CreateOrderRequest;
import org.example.backend.pos.service.PosService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Real commits from parallel threads, so the ingredient row locks are exercised. Not
 * {@code @Transactional}: fixtures are committed and removed in {@link #cleanUp()}.
 * Run it against a throwaway database, never a shared one.
 */
@SpringBootTest
class StockGuardConcurrencyTests {
    static { BackendApplication.loadDotenv(); }

    private static final int TIMEOUT_SECONDS = 30;

    @Autowired JdbcTemplate jdbc;
    @Autowired PosService posService;
    @Autowired CartService cartService;

    private long categoryId, ingredientId, menuId, customerId;
    private String customerEmail;
    private final List<Long> tableIds = new ArrayList<>();

    @BeforeEach
    void createFixture() {
        String unique = UUID.randomUUID().toString().substring(0, 8);
        categoryId = jdbc.queryForObject("INSERT INTO categories(name,slug) VALUES (?,?) RETURNING id",
                Long.class, "Stock Race " + unique, "stock-race-" + unique);
        ingredientId = jdbc.queryForObject("""
                INSERT INTO ingredients(name,sku,category,unit,stock_quantity,reorder_level,cost_per_unit)
                VALUES (?, ?, 'Test', 'kg', 1.000, 0, 1.00) RETURNING id
                """, Long.class, "Race Beef " + unique, "RACE-" + unique.toUpperCase());
        menuId = jdbc.queryForObject("""
                INSERT INTO menu_items(sku,name,category_id,price,cost_price)
                VALUES (?, ?, ?, 10.00, 1.00) RETURNING id
                """, Long.class, "ZR-" + ThreadLocalRandom.current().nextInt(1000, 10000), "Race Pho " + unique, categoryId);
        jdbc.update("INSERT INTO menu_item_ingredients(menu_item_id,ingredient_id,quantity_required,unit) VALUES (?,?,0.600,'kg')",
                menuId, ingredientId);

        jdbc.update("INSERT INTO roles(name,display_name,is_staff) VALUES ('CUSTOMER','Customer',false) ON CONFLICT (name) DO NOTHING");
        customerEmail = "race." + unique + "@example.test";
        customerId = jdbc.queryForObject("""
                INSERT INTO users(role_id,username,email,password_hash,full_name)
                VALUES ((SELECT id FROM roles WHERE name='CUSTOMER'), ?, ?,
                        '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', 'Race Customer')
                RETURNING id
                """, Long.class, "rc" + unique, customerEmail);
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM inventory_transactions WHERE ingredient_id=?", ingredientId);
        for (Long tableId : tableIds) jdbc.update("DELETE FROM orders WHERE table_id=?", tableId);
        jdbc.update("DELETE FROM orders WHERE customer_id=?", customerId);
        jdbc.update("DELETE FROM carts WHERE customer_id=?", customerId);
        jdbc.update("DELETE FROM menu_item_ingredients WHERE menu_item_id=?", menuId);
        jdbc.update("DELETE FROM menu_items WHERE id=?", menuId);
        jdbc.update("DELETE FROM ingredients WHERE id=?", ingredientId);
        for (Long tableId : tableIds) jdbc.update("DELETE FROM restaurant_tables WHERE id=?", tableId);
        jdbc.update("DELETE FROM users WHERE id=?", customerId);
        jdbc.update("DELETE FROM categories WHERE id=?", categoryId);
        tableIds.clear();
    }

    @Test void twoCashiersRacingForTheLastPortionCannotBothWin() throws Exception {
        long a = table(), b = table();
        List<Outcome> results = race(List.of(() -> placePos(a), () -> placePos(b)));

        assertEquals(1, count(results, Outcome.OK));
        assertEquals(1, count(results, Outcome.SHORT));
        assertStock("0.400");
        assertEquals(1, ordersOnTables());
        assertEquals(1, usageRows());
    }

    @Test void manyParallelOrdersNeverOverdrawStock() throws Exception {
        jdbc.update("UPDATE ingredients SET stock_quantity=3.000 WHERE id=?", ingredientId);
        List<Callable<Outcome>> calls = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            long t = table();
            calls.add(() -> placePos(t));
        }
        List<Outcome> results = race(calls);

        assertEquals(5, count(results, Outcome.OK), "3.0 kg covers exactly five 0.6 kg portions");
        assertEquals(3, count(results, Outcome.SHORT));
        assertStock("0.000");
        assertEquals(5, ordersOnTables());
    }

    @Test void cashierAndOnlineCheckoutRacingForTheLastPortionCannotBothWin() throws Exception {
        long t = table();
        long cartId = jdbc.queryForObject("INSERT INTO carts(customer_id,order_type,status) VALUES (?, 'TAKEAWAY','ACTIVE') RETURNING id",
                Long.class, customerId);
        jdbc.update("INSERT INTO cart_items(cart_id,menu_item_id,quantity) VALUES (?,?,1)", cartId, menuId);

        List<Outcome> results = race(List.of(() -> placePos(t), this::checkout));

        assertEquals(1, count(results, Outcome.OK));
        assertEquals(1, count(results, Outcome.SHORT));
        assertStock("0.400");
        boolean cashierWon = results.get(0) == Outcome.OK;
        assertEquals(cashierWon ? 1 : 0, ordersOnTables());
        assertEquals(cashierWon ? "ACTIVE" : "CHECKED_OUT",
                jdbc.queryForObject("SELECT status FROM carts WHERE id=?", String.class, cartId),
                "The losing checkout must leave the cart as it was");
    }

    @Test void aRejectedOrderLeavesNothingBehind() {
        jdbc.update("UPDATE ingredients SET stock_quantity=0.500 WHERE id=?", ingredientId);
        long t = table();
        assertEquals(Outcome.SHORT, placePos(t));
        assertEquals(0, ordersOnTables());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM order_items WHERE menu_item_id=?", Integer.class, menuId));
        assertEquals("AVAILABLE", jdbc.queryForObject("SELECT upper(status) FROM restaurant_tables WHERE id=?", String.class, t));
        assertEquals(0, usageRows());
        assertStock("0.500");
    }

    @Test void cancellingWhileAnotherOrderIsPlacedKeepsStockConsistent() throws Exception {
        long first = table(), second = table();
        assertEquals(Outcome.OK, placePos(first));
        long firstOrder = jdbc.queryForObject("SELECT id FROM orders WHERE table_id=?", Long.class, first);

        List<Outcome> results = race(List.of(
                () -> { posService.cancelOrder(firstOrder, null); return Outcome.OK; },
                () -> placePos(second)));

        assertEquals(Outcome.OK, results.get(0), "Cancel must not deadlock or fail");
        int open = jdbc.queryForObject(
                "SELECT count(*) FROM orders WHERE table_id IN (?,?) AND status <> 'CANCELLED'", Integer.class, first, second);
        // Whatever the interleaving, stock = start - 0.6 per order still open
        assertStock(new BigDecimal("1.000").subtract(new BigDecimal("0.600").multiply(BigDecimal.valueOf(open))).toPlainString());
    }

    // ---- helpers --------------------------------------------------------------------------

    private enum Outcome { OK, SHORT }

    private long table() {
        long id = jdbc.queryForObject("INSERT INTO restaurant_tables(table_number,capacity) VALUES ("
                + StockGuardTests.FREE_TABLE_NUMBER + ",4) RETURNING id", Long.class);
        tableIds.add(id);
        return id;
    }

    private Outcome placePos(long tableId) {
        return expectingShortage(() -> posService.createOrder(
                new CreateOrderRequest(tableId, 1, List.of(new CreateOrderRequest.Item(menuId, 1))), null));
    }

    private Outcome checkout() {
        return expectingShortage(() -> cartService.checkout(customerEmail,
                new CheckoutCartRequest("Race", "0912345678", "Test address")));
    }

    private static Outcome expectingShortage(Runnable call) {
        try {
            call.run();
            return Outcome.OK;
        } catch (ResponseStatusException e) {
            if (e.getStatusCode().value() == 409 && e.getReason() != null && e.getReason().startsWith("Not enough")) {
                return Outcome.SHORT;
            }
            throw e;
        }
    }

    /** Starts every call at the same moment and waits for all of them. */
    private static List<Outcome> race(List<Callable<Outcome>> calls) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(calls.size());
        try {
            CountDownLatch ready = new CountDownLatch(calls.size());
            CountDownLatch go = new CountDownLatch(1);
            List<Future<Outcome>> futures = new ArrayList<>();
            for (Callable<Outcome> call : calls) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return call.call();
                }));
            }
            assertTrue(ready.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
            go.countDown();
            List<Outcome> results = new ArrayList<>();
            for (Future<Outcome> f : futures) results.add(f.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private static long count(List<Outcome> results, Outcome outcome) {
        return results.stream().filter(o -> o == outcome).count();
    }

    private int ordersOnTables() {
        int n = 0;
        for (Long t : tableIds) n += jdbc.queryForObject("SELECT count(*) FROM orders WHERE table_id=?", Integer.class, t);
        return n;
    }

    private int usageRows() {
        return jdbc.queryForObject("SELECT count(*) FROM inventory_transactions WHERE ingredient_id=? AND type='USAGE'",
                Integer.class, ingredientId);
    }

    private void assertStock(String expected) {
        BigDecimal actual = jdbc.queryForObject("SELECT stock_quantity FROM ingredients WHERE id=?", BigDecimal.class, ingredientId);
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "stock is " + actual);
    }
}
