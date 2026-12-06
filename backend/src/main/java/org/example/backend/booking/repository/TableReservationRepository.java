package org.example.backend.booking.repository;

import org.example.backend.booking.entity.TableReservation;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TableReservationRepository extends JpaRepository<TableReservation, Long> {
}
