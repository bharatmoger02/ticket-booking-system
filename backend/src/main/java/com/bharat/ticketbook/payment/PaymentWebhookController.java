package com.bharat.ticketbook.payment;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
@RestController
@RequiredArgsConstructor
public class PaymentWebhookController {

    private final WebhookSignatureVerifier verifier;
    private final JsonMapper jsonMapper;
    private final PaymentWebhookService webhookService;

    @PostMapping("/api/webhooks/payment")
    public ResponseEntity<Void> receive(
            @RequestBody byte[] body,                                   // raw bytes: exactly what was signed
            @RequestHeader(name = "X-Gateway-Signature", required = false) String signature) {

        if (!verifier.isValid(body, signature)) {
            log.warn("Rejected webhook with a missing or wrong signature");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        PaymentWebhookEvent event;
        try {
            event = jsonMapper.readValue(body, PaymentWebhookEvent.class);   // parse only after verifying
        } catch (JacksonException e) {
            log.warn("Signed webhook with unreadable JSON", e);
            return ResponseEntity.badRequest().build();
        }

        webhookService.handle(event);
        return ResponseEntity.ok().build();                              // 200: gateway stops retrying
    }
}