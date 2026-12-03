package org.example.backend.pos.dto;

public record ReservationDto(
        String id,
        String customerName,
        String phone,
        String time,
        String date,
        int guests,
        String zone,
        String tableNumber,
        String status
) {}
