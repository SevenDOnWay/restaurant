package org.example.backend.pos.dto;

import java.util.List;

public record SeatReservationResponse(
        List<ReservationDto> reservations,
        List<TableDto> tables
) {}
