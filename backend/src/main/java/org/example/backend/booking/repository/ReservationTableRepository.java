package org.example.backend.booking.repository;

import org.example.backend.booking.entity.ReservationTable;
import org.example.backend.booking.entity.ReservationTableId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ReservationTableRepository extends JpaRepository<ReservationTable, ReservationTableId> {

    List<ReservationTable> findByReservationId(Long reservationId);

    List<ReservationTable> findByTableId(Long tableId);
}
