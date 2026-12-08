package org.example.backend.booking.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalTime;

public record CreateTableReservationRequest(
        @Size(max = 120, message = "Customer name must be at most 120 characters")
        String customerName,

        @NotNull(message = "Date is required")
        @FutureOrPresent(message = "Reservation date cannot be in the past")
        LocalDate date,

        @NotNull(message = "Time is required")
        LocalTime time,

        @NotNull(message = "Number of guests is required")
        @Min(value = 1, message = "At least 1 guest is required")
        @Max(value = 50, message = "For more than 50 guests, please call the restaurant")
        Integer guests,

        @NotBlank(message = "Seating area is required")
        @Size(max = 40, message = "Seating area is too long")
        String area,

        @Pattern(regexp = "^$|^[0-9+().\\-\\s]{8,25}$", message = "Phone number is invalid")
        String phone,

        @Size(max = 1000, message = "Note must be at most 1000 characters")
        String note,

        /** Optional. Only used for guests; logged-in users get the mail at their account address. */
        @Email(message = "Email address is invalid")
        @Size(max = 120, message = "Email must be at most 120 characters")
        String email
) {
        /** Keeps existing callers working: no email. */
        public CreateTableReservationRequest(String customerName, LocalDate date, LocalTime time, Integer guests,
                                             String area, String phone, String note) {
                this(customerName, date, time, guests, area, phone, note, null);
        }
}