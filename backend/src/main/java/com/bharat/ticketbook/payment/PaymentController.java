package com.bharat.ticketbook.payment;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping("/api/bookings/{bookingId}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentOrderResponse initiate(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID bookingId) {
        return paymentService.initiate(UUID.fromString(jwt.getSubject()), bookingId);
    }
}