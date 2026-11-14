package org.example.backend;

import org.example.backend.booking.dto.CreateTableReservationRequest;
import org.example.backend.booking.dto.TableReservationResponse;
import org.example.backend.booking.entity.BookingStatus;
import org.example.backend.booking.entity.Reservation;
import org.example.backend.booking.entity.RestaurantTable;
import org.example.backend.booking.repository.ReservationRepository;
import org.example.backend.booking.repository.ReservationTableRepository;
import org.example.backend.booking.repository.RestaurantTableRepository;
import org.example.backend.booking.service.BookingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class BackendApplicationTests {

	static {
		BackendApplication.loadDotenv();
	}

	@Autowired
	private ReservationRepository reservationRepository;

	@Autowired
	private RestaurantTableRepository restaurantTableRepository;

	@Autowired
	private ReservationTableRepository reservationTableRepository;

	@Autowired
	private BookingService bookingService;

	@Test
	void contextLoads() {
	}

	@Test
	void testReservationAndTableRepositories() {
		List<RestaurantTable> tables = restaurantTableRepository.findAll();
		System.out.println("Found " + tables.size() + " restaurant tables.");
		assertNotNull(tables);
		assertFalse(tables.isEmpty());

		List<Reservation> reservations = reservationRepository.findAll();
		System.out.println("Found " + reservations.size() + " existing reservations.");
		assertNotNull(reservations);

		OffsetDateTime now = OffsetDateTime.now();
		List<RestaurantTable> available = restaurantTableRepository.findAvailableTables(
				"INDOOR", 2, now.plusDays(1), now.plusDays(1).plusHours(2)
		);
		System.out.println("Found " + available.size() + " available INDOOR tables for tomorrow.");
		assertNotNull(available);
	}

	@Test
	void testCreateTableReservationEndToEnd() {
		LocalDate tomorrow = LocalDate.now().plusDays(1);
		LocalTime time = LocalTime.of(18, 0);

		CreateTableReservationRequest request = new CreateTableReservationRequest(
				"Integration Test Customer",
				tomorrow,
				time,
				2,
				"Indoor",
				"0912345678",
				"Window seat please"
		);

		TableReservationResponse response = bookingService.createTableReservation(request, null);

		assertNotNull(response);
		assertNotNull(response.id());
		assertNotNull(response.reservationCode());
		assertTrue(response.reservationCode().matches("^RSV-[0-9]{8}-[0-9]{4}$"),
				"Reservation code must match DB check constraint: " + response.reservationCode());
		assertEquals("Integration Test Customer", response.customerName());
		assertEquals("0912345678", response.phone());
		assertEquals(2, response.guests());
		assertNotNull(response.tableNumber(), "Table should be assigned");
		assertEquals(BookingStatus.CONFIRMED, response.status());

		// Verify join entry in reservation_tables
		var tablesJoined = reservationTableRepository.findByReservationId(response.id());
		assertFalse(tablesJoined.isEmpty(), "Reservation should be linked to an assigned table");

		System.out.println("=========================================");
		System.out.println("Reservation Created Successfully!");
		System.out.println("Code: " + response.reservationCode());
		System.out.println("Table Number: " + response.tableNumber());
		System.out.println("Status: " + response.status());
		System.out.println("=========================================");

		// Clean up created test record
		reservationTableRepository.deleteAll(tablesJoined);
		reservationRepository.deleteById(response.id());
	}
}
