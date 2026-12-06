package org.example.backend.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;
import org.example.backend.inventory.dto.AdjustStockRequest;
import org.example.backend.inventory.entity.Ingredient;
import org.example.backend.inventory.entity.InventoryTransaction;
import org.example.backend.inventory.entity.StockMovementType;
import org.example.backend.inventory.entity.StockStatus;
import org.example.backend.inventory.repository.IngredientRepository;
import org.example.backend.inventory.repository.InventoryTransactionRepository;
import org.example.backend.inventory.repository.SupplierRepository;
import org.example.backend.inventory.service.IngredientService;
import org.example.backend.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Pure unit tests: no Spring context and no database needed. */
class IngredientServiceTests {

    private final IngredientRepository ingredients = mock(IngredientRepository.class);
    private final InventoryTransactionRepository transactions = mock(InventoryTransactionRepository.class);
    private IngredientService service;
    private Ingredient beef;

    @BeforeEach
    void setUp() {
        service = new IngredientService(ingredients, mock(SupplierRepository.class), transactions, mock(UserRepository.class));
        beef = new Ingredient();
        beef.setName("Beef sirloin");
        beef.setUnit("kg");
        beef.setStockQuantity(new BigDecimal("10"));
        beef.setReorderLevel(new BigDecimal("20"));
        when(ingredients.findForUpdate(1L)).thenReturn(Optional.of(beef));
    }

    private AdjustStockRequest request(StockMovementType type, String qty) {
        return new AdjustStockRequest(type, new BigDecimal(qty), "test");
    }

    @Test
    void restockAddsStockAndWritesLog() {
        service.adjust(1L, request(StockMovementType.RESTOCK, "2.5"), null);

        assertEquals(0, new BigDecimal("12.5").compareTo(beef.getStockQuantity()));
        assertEquals(true, beef.getLastRestockedAt() != null);
        ArgumentCaptor<InventoryTransaction> log = ArgumentCaptor.forClass(InventoryTransaction.class);
        verify(transactions).save(log.capture());
        assertEquals(StockMovementType.RESTOCK, log.getValue().getType());
        assertEquals(0, new BigDecimal("2.5").compareTo(log.getValue().getQuantityChange()));
        assertEquals(0, new BigDecimal("12.5").compareTo(log.getValue().getQuantityAfter()));
    }

    @Test
    void wasteCannotTakeStockBelowZero() {
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.adjust(1L, request(StockMovementType.WASTE, "10.5"), null));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        assertEquals(0, new BigDecimal("10").compareTo(beef.getStockQuantity()));
        verify(transactions, never()).save(any());
    }

    @Test
    void wasteRemovesStockAndLogsNegativeChange() {
        service.adjust(1L, request(StockMovementType.WASTE, "4"), null);

        assertEquals(0, new BigDecimal("6").compareTo(beef.getStockQuantity()));
        ArgumentCaptor<InventoryTransaction> log = ArgumentCaptor.forClass(InventoryTransaction.class);
        verify(transactions).save(log.capture());
        assertEquals(0, new BigDecimal("-4").compareTo(log.getValue().getQuantityChange()));
    }

    @Test
    void adjustmentSetsTheCountedQuantity() {
        service.adjust(1L, request(StockMovementType.ADJUSTMENT, "7"), null);

        assertEquals(0, new BigDecimal("7").compareTo(beef.getStockQuantity()));
        ArgumentCaptor<InventoryTransaction> log = ArgumentCaptor.forClass(InventoryTransaction.class);
        verify(transactions).save(log.capture());
        assertEquals(0, new BigDecimal("-3").compareTo(log.getValue().getQuantityChange()));
    }

    @Test
    void adjustmentToSameCountIsRejected() {
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.adjust(1L, request(StockMovementType.ADJUSTMENT, "10"), null));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
    }

    @Test
    void restockNeedsPositiveQuantityAndManualInitialIsRejected() {
        assertThrows(ResponseStatusException.class, () -> service.adjust(1L, request(StockMovementType.RESTOCK, "0"), null));
        assertThrows(ResponseStatusException.class, () -> service.adjust(1L, request(StockMovementType.INITIAL, "5"), null));
    }

    @Test
    void unknownIngredientIsNotFound() {
        when(ingredients.findForUpdate(99L)).thenReturn(Optional.empty());
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.adjust(99L, request(StockMovementType.RESTOCK, "1"), null));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
    }

    @Test
    void stockStatusBoundaries() {
        // reorder level 20 -> critical line is 7
        assertEquals(StockStatus.LOW, statusFor("7.01"));
        assertEquals(StockStatus.CRITICAL, statusFor("7"));
        assertEquals(StockStatus.CRITICAL, statusFor("0.1"));
        assertEquals(StockStatus.OUT, statusFor("0"));
        assertEquals(StockStatus.LOW, statusFor("19.99"));
        assertEquals(StockStatus.OK, statusFor("20"));
    }

    private StockStatus statusFor(String stock) {
        beef.setStockQuantity(new BigDecimal(stock));
        return beef.status();
    }
}
