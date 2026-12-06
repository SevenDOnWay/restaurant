package org.example.backend.pos.dto;

import java.math.BigDecimal;

/** amountReceived is optional and only used for cash. */
public record PaymentRequest(
    String paymentMethod,
    BigDecimal amountReceived
) {}
