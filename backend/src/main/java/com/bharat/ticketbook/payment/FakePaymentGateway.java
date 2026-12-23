package com.bharat.ticketbook.payment;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Stand-in gateway: makes up ids, and behaves like a real one for idempotency keys. */
@Component
public class FakePaymentGateway implements PaymentGateway {

    private final Map<String, String> refundIdByKey = new ConcurrentHashMap<>();
    private final Map<String, Set<String>> refundIdsByPayment = new ConcurrentHashMap<>();

    @Override
    public GatewayOrder createOrder(BigDecimal amount, String receipt) {
        String orderId = "order_" + UUID.randomUUID().toString().replace("-", "");
        return new GatewayOrder(orderId, amount, "INR");
    }

    @Override
    public String refund(String gatewayPaymentId, String idempotencyKey) {
        // Same key → same refund, exactly once (computeIfAbsent is atomic per key)
        String refundId = refundIdByKey.computeIfAbsent(idempotencyKey,
                k -> "rfnd_" + UUID.randomUUID().toString().replace("-", ""));
        refundIdsByPayment.computeIfAbsent(gatewayPaymentId, k -> ConcurrentHashMap.newKeySet()).add(refundId);
        return refundId;
    }

    /** For tests: how many distinct refunds were really made for a payment (must never exceed 1). */
    public int refundsMadeFor(String gatewayPaymentId) {
        return refundIdsByPayment.getOrDefault(gatewayPaymentId, Set.of()).size();
    }
}