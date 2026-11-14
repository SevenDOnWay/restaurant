package org.example.backend;

import org.example.backend.booking.entity.Reservation;
import org.example.backend.booking.entity.RestaurantTable;
import org.example.backend.booking.repository.ReservationRepository;
import org.example.backend.booking.repository.RestaurantTableRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
class BackendApplicationTests {

	static {
		BackendApplication.loadDotenv();
	}

	@Autowired
	private ReservationRepository reservationRepository;

	@Autowired
	private RestaurantTableRepository restaurantTableRepository;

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

		// Test availability query
		OffsetDateTime now = OffsetDateTime.now();
		List<RestaurantTable> available = restaurantTableRepository.findAvailableTables(
				"INDOOR", 2, now.plusDays(1), now.plusDays(1).plusHours(2)
		);
		System.out.println("Found " + available.size() + " available INDOOR tables for tomorrow.");
		assertNotNull(available);
	}
}
