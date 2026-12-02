package org.example.backend.booking.dto;

import org.example.backend.booking.entity.BookingStatus;
import org.example.backend.booking.entity.Reservation;
import org.example.backend.booking.entity.RestaurantTable;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;

public record TableReservationResponse(
        Long id,
        String reservationCode,
        String type,
        String customerName,
        LocalDate date,
        LocalTime time,
        Integer guests,
        String area,
        String tableNumber,
        String phone,
        String note,
        BookingStatus status,
        OffsetDateTime createdAt
) {
    public static TableReservationResponse from(Reservation reservation, String areaLabel, RestaurantTable table) {
        ZoneId zone = ZoneId.of("Asia/Ho_Chi_Minh");
        LocalDate date = reservation.getStartTime().atZoneSameInstant(zone).toLocalDate();
        LocalTime time = reservation.getStartTime().atZoneSameInstant(zone).toLocalTime();

        return new TableReservationResponse(
                reservation.getId(),
                reservation.getReservationCode(),
                "TABLE",
                reservation.getContactName(),
                date,
                time,
                reservation.getPartySize(),
                areaLabel != null ? areaLabel : (table != null ? table.getZone() : "Indoor"),
                table != null ? table.getTableNumber() : null,
                reservation.getContactPhone(),
                reservation.getSpecialRequest(),
                reservation.getStatus(),
                reservation.getCreatedAt()
        );
    }
}
