package com.bharat.ticketbook.payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentOrderResponse(
        UUID paymentId,
        String gatewayOrderId,
        BigDecimal amount,
        String currency,
        Instant payBefore) {}      // the hold's expires_at: the checkout page shows a countdown