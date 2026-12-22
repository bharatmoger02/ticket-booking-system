package com.bharat.ticketbook.payment;

import java.math.BigDecimal;

public record PaymentWebhookEvent(
        String event,          // payment.success | payment.failed | refund.processed
        String orderId,
        String paymentId,
        BigDecimal amount,
        PaymentMethod method) {
}