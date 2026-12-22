package com.bharat.ticketbook.payment;

import com.bharat.ticketbook.config.PaymentProperties;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;

/** Proves a webhook came from the gateway: HMAC-SHA256 of the raw body with a shared secret (§3.4 step 1). */
@Component
public class WebhookSignatureVerifier {

    private final SecretKeySpec key;

    public WebhookSignatureVerifier(PaymentProperties props) {
        String secret = props.webhookSecret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("app.payment.webhook-secret must be at least 32 bytes");
        }
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    /** Hex HMAC of the body. Public so tests (and later the fake gateway) can sign events. */
    public String sign(byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");    // Mac is not thread-safe: a new one per call
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal(body));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public boolean isValid(byte[] body, String signatureHex) {
        if (signatureHex == null) {
            return false;
        }
        byte[] expected = sign(body).getBytes(StandardCharsets.US_ASCII);
        byte[] given = signatureHex.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(expected, given);   // constant time: no timing leak
    }
}