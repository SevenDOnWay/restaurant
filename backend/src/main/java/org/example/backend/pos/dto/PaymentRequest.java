package org.example.backend.pos.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * amountReceived is optional and only used for cash.
 * customerEmail is optional: where to email the receipt; when blank the customer's account address is used.
 */
public record PaymentRequest(
    String paymentMethod,
    BigDecimal amountReceived,

    @Email(message = "Email address is invalid")
    @Size(max = 120, message = "Email must be at most 120 characters")
    String customerEmail
) {
    /** Keeps existing callers working: no receipt address. */
    public PaymentRequest(String paymentMethod, BigDecimal amountReceived) {
        this(paymentMethod, amountReceived, null);
    }
}
