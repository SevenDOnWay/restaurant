package org.example.backend.pos;

import org.example.backend.BackendApplication;
import org.example.backend.pos.controller.PosController;
import org.example.backend.pos.dto.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
public class PosControllerTests {

    static {
        BackendApplication.loadDotenv();
    }

    @Autowired
    private PosController posController;

    @Test
    void testGetTables() {
        List<TableDto> tables = posController.getTables();
        assertNotNull(tables);
        assertFalse(tables.isEmpty(), "Tables list should not be empty");
        
        TableDto t = tables.get(0);
        assertNotNull(t.id());
        assertNotNull(t.tableNumber());
        assertNotNull(t.status());
        assertNotNull(t.zone());
    }

    @Test
    void testGetReservations() {
        List<ReservationDto> reservations = posController.getReservations();
        assertNotNull(reservations);
        assertFalse(reservations.isEmpty(), "Reservations list should not be empty");

        ReservationDto r = reservations.get(0);
        assertNotNull(r.id());
        assertNotNull(r.customerName());
        assertNotNull(r.phone());
        assertNotNull(r.time());
        assertNotNull(r.status());
    }

    @Test
    void testGetUnpaidOrders() {
        List<UnpaidOrderDto> unpaid = posController.getUnpaidOrders();
        assertNotNull(unpaid);
        // It's fine if empty or non-empty, but each item must have valid structure
        for (UnpaidOrderDto order : unpaid) {
            assertNotNull(order.orderId());
            assertNotNull(order.tableNumber());
            assertNotNull(order.items());
            assertTrue(order.total() >= 0);
        }
    }

    @Test
    void testUpdateTableStatus() {
        List<TableDto> initial = posController.getTables();
        assertFalse(initial.isEmpty());
        TableDto target = initial.get(0);
        Long id = Long.valueOf(target.id());

        // Update to OUT_OF_SERVICE
        List<TableDto> updated = posController.updateTableStatus(id, new TableStatusRequest("OUT_OF_SERVICE"));
        TableDto found = updated.stream().filter(t -> t.id().equals(target.id())).findFirst().orElse(null);
        assertNotNull(found);
        assertEquals("OUT_OF_SERVICE", found.status());

        // Revert back
        posController.updateTableStatus(id, new TableStatusRequest(target.status()));
    }
}
