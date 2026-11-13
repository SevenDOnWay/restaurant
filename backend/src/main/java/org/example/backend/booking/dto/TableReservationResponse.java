package org.example.backend.booking.dto;

import org.example.backend.booking.entity.BookingStatus;
import org.example.backend.booking.entity.TableReservation;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;

public record TableReservationResponse(
        Long id,
        String type,
        String customerName,
        LocalDate date,
        LocalTime time,
        Integer guests,
        String area,
        String phone,
        String note,
        BookingStatus status,
        OffsetDateTime createdAt
) {
    public static TableReservationResponse from(TableReservation reservation) {
        return new TableReservationResponse(
                reservation.getId(),
                "TABLE",
                reservation.getCustomerName(),
                reservation.getDate(),
                reservation.getTime(),
                reservation.getGuests(),
                reservation.getArea(),
                reservation.getPhone(),
                reservation.getNote(),
                reservation.getStatus(),
                reservation.getCreatedAt()
        );
    }
}
