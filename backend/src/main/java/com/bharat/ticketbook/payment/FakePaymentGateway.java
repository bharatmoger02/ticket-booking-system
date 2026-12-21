package com.bharat.ticketbook.payment;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

/** Stand-in gateway: makes up order ids. Step 4b adds a way to fake its webhooks. */
@Component
public class FakePaymentGateway implements PaymentGateway {

    @Override
    public GatewayOrder createOrder(BigDecimal amount, String receipt) {
        String orderId = "order_" + UUID.randomUUID().toString().replace("-", "");
        return new GatewayOrder(orderId, amount, "INR");
    }
}