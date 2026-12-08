package org.example.backend.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.example.backend.booking.dto.CreateTableReservationRequest;
import org.example.backend.booking.entity.Reservation;
import org.example.backend.booking.entity.RestaurantTable;
import org.example.backend.booking.repository.DeliveryOrderRepository;
import org.example.backend.booking.repository.ReservationRepository;
import org.example.backend.booking.repository.ReservationTableRepository;
import org.example.backend.booking.repository.RestaurantTableRepository;
import org.example.backend.booking.service.BookingService;
import org.example.backend.menu.MenuItemRepository;
import org.example.backend.notification.NotificationEvents.BookingConfirmedEvent;
import org.example.backend.user.User;
import org.example.backend.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

/** BookingService publishes the right event (and nothing on failure). No Spring context, no database. */
class BookingEmailEventTests {

    private final ReservationRepository reservations = mock(ReservationRepository.class);
    private final RestaurantTableRepository tables = mock(RestaurantTableRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private BookingService service;

    @BeforeEach
    void setUp() {
        service = new BookingService(reservations, tables, mock(ReservationTableRepository.class), users,
                mock(DeliveryOrderRepository.class), mock(MenuItemRepository.class), events);

        RestaurantTable table = mock(RestaurantTable.class);
        when(table.getId()).thenReturn(3L);
        when(table.getTableNumber()).thenReturn("T03");
        when(table.getZone()).thenReturn("INDOOR");
        when(tables.findAvailableTables(any(), any(Integer.class), any(), any())).thenReturn(List.of(table));
        when(reservations.save(any(Reservation.class))).thenAnswer(inv -> {
            Reservation r = inv.getArgument(0);
            ReflectionTestUtils.setField(r, "id", 42L);
            return r;
        });
    }

    private static CreateTableReservationRequest request(String email) {
        return new CreateTableReservationRequest("Guest", LocalDate.now().plusDays(1), LocalTime.of(19, 0), 4,
                "Indoor", "0912345678", null, email);
    }

    private BookingConfirmedEvent publishedEvent() {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(captor.capture());
        return (BookingConfirmedEvent) captor.getValue();
    }

    @Test
    void loggedInUserGetsMailAtAccountAddress() {
        User user = new User();
        user.setName("Member");
        user.setEmail("member@x.com");
        ReflectionTestUtils.setField(user, "id", 9L);
        when(users.findByEmail("member@x.com")).thenReturn(Optional.of(user));

        service.createTableReservation(request("ignored@x.com"), "member@x.com");

        BookingConfirmedEvent e = publishedEvent();
        assertEquals(42L, e.reservationId());
        assertEquals("member@x.com", e.toEmail());
    }

    @Test
    void guestWithEmailGetsMail() {
        service.createTableReservation(request(" guest@x.com "), null);
        assertEquals("guest@x.com", publishedEvent().toEmail());
    }

    @Test
    void guestWithoutEmailPublishesNoRecipientAndBookingStillSucceeds() {
        var response = service.createTableReservation(request(null), null);
        assertEquals("T03", response.tableNumber());
        assertNull(publishedEvent().toEmail()); // EmailService logs "no email" and skips
    }

    @Test
    void failedBookingPublishesNothing() {
        CreateTableReservationRequest badTime = new CreateTableReservationRequest("Guest",
                LocalDate.now().plusDays(1), LocalTime.of(3, 0), 4, "Indoor", "0912345678", null, "g@x.com");
        assertThrows(IllegalArgumentException.class, () -> service.createTableReservation(badTime, null));
        verify(events, never()).publishEvent(any(Object.class));
    }
}
