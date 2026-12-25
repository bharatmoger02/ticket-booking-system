package com.bharat.ticketbook.payment;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.UUID;

/** Plays the payment company: "the customer paid this order". Only for development and the public demo. */
@RestController
@Profile({"local", "demo"})
@RequiredArgsConstructor
public class FakeCheckoutController {

    public record PayRequest(String orderId, BigDecimal amount) {}

    private final PaymentWebhookService webhookService;

    @PostMapping("/api/dev/pay")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void pay(@RequestBody PayRequest request) {
        webhookService.handle(new PaymentWebhookEvent("payment.success", request.orderId(),
                "pay_" + UUID.randomUUID(), request.amount(), PaymentMethod.UPI));
    }
}