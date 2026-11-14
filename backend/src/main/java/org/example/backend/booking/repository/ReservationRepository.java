package org.example.backend.booking.repository;

import org.example.backend.booking.entity.Reservation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    Optional<Reservation> findByReservationCode(String reservationCode);

    List<Reservation> findByCustomerIdOrderByStartTimeDesc(Long customerId);

    long countByReservationCodeStartingWith(String prefix);
}
