package com.bharat.ticketbook.payment;

import java.math.BigDecimal;

/** What we need from a payment gateway. Real gateways implement this over HTTP. */
public interface PaymentGateway {
    /** receipt = our own reference, so the gateway's dashboard can be matched to our booking. */
    GatewayOrder createOrder(BigDecimal amount, String receipt);
    String refund(String gatewayPaymentId, String idempotencyKey);
}