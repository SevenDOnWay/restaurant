package org.example.backend.booking.repository;

import org.example.backend.booking.entity.RestaurantTable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;

@Repository
public interface RestaurantTableRepository extends JpaRepository<RestaurantTable, Long> {

    List<RestaurantTable> findByIsActiveTrueAndZoneIgnoreCaseAndCapacityGreaterThanEqualOrderByCapacityAsc(
            String zone, Integer capacity
    );

    List<RestaurantTable> findByIsActiveTrueAndCapacityGreaterThanEqualOrderByCapacityAsc(
            Integer capacity
    );

    @Query("""
        SELECT t FROM RestaurantTable t
        WHERE t.isActive = true
          AND t.capacity >= :capacity
          AND (:zone IS NULL OR UPPER(t.zone) = UPPER(:zone))
          AND t.id NOT IN (
              SELECT rt.tableId FROM ReservationTable rt
              JOIN Reservation r ON rt.reservationId = r.id
              WHERE r.status NOT IN (org.example.backend.booking.entity.BookingStatus.CANCELLED, org.example.backend.booking.entity.BookingStatus.NO_SHOW)
                AND r.startTime < :endTime
                AND r.endTime > :startTime
          )
        ORDER BY t.capacity ASC, t.tableNumber ASC
    """)
    List<RestaurantTable> findAvailableTables(
            @Param("zone") String zone,
            @Param("capacity") Integer capacity,
            @Param("startTime") OffsetDateTime startTime,
            @Param("endTime") OffsetDateTime endTime
    );
}
