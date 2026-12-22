package com.bharat.ticketbook.payment;

import com.bharat.ticketbook.booking.BookingRepository;
import com.bharat.ticketbook.ticket.Ticket;
import com.bharat.ticketbook.ticket.TicketRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

/** Applies a verified gateway event. Safe to receive the same event any number of times. */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentWebhookService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcTemplate jdbc;
    private final TicketRepository ticketRepository;
    private final BookingRepository bookingRepository;

    private record LockedPayment(UUID id, String status, BigDecimal amount, UUID bookingId) {}

    @Transactional
    public void handle(PaymentWebhookEvent event) {
        // Step 2: lock the payment row. A duplicate delivery waits here until we commit
        List<LockedPayment> rows = jdbc.query("""
                SELECT id, status, amount, booking_id FROM payments
                WHERE  gateway_order_id = ?
                FOR UPDATE
                """,
                (rs, n) -> new LockedPayment(rs.getObject("id", UUID.class), rs.getString("status"),
                        rs.getBigDecimal("amount"), rs.getObject("booking_id", UUID.class)),
                event.orderId());

        if (rows.isEmpty()) {
            log.warn("Webhook for unknown order {}", event.orderId());
            return;                                    // still 200: retrying will not make it known
        }
        LockedPayment payment = rows.getFirst();

        switch (event.event()) {
            case "payment.success" -> onSuccess(payment, event);
            case "payment.failed" -> onFailure(payment);
            case "refund.processed" -> onRefund(payment);
            case null, default -> log.warn("Ignoring webhook event type {}", event.event());
        }
    }

    // Steps 3 + 5
    private void onSuccess(LockedPayment payment, PaymentWebhookEvent event) {
        if (!payment.status().equals("INITIATED") && !payment.status().equals("FAILED")) {
            log.info("Duplicate success for payment {} (already {})", payment.id(), payment.status());
            return;
        }
        String method = event.method() == null ? null : event.method().name();

        // Mismatch: never confirm. compareTo, not equals: 250.0 and 250.00 are the same amount
        if (event.amount() == null || event.amount().compareTo(payment.amount()) != 0) {
            jdbc.update("""
                    UPDATE payments SET status = 'REFUND_PENDING', review_reason = 'AMOUNT_MISMATCH',
                                        gateway_payment_id = ?, method = ?, updated_at = now()
                    WHERE  id = ?
                    """, event.paymentId(), method, payment.id());
            return;
        }

        // The compare-and-set that races the expiry job and the user's Cancel
        int confirmed = jdbc.update("""
                UPDATE bookings SET status = 'CONFIRMED', version = version + 1
                WHERE  id = ? AND status = 'PENDING'
                """, payment.bookingId());

        if (confirmed == 1) {
            jdbc.update("""
                    UPDATE show_seats SET status = 'BOOKED'
                    WHERE  booking_id = ? AND status = 'HELD'
                    """, payment.bookingId());
            jdbc.update("""
                    UPDATE payments SET status = 'SUCCESS', gateway_payment_id = ?, method = ?, updated_at = now()
                    WHERE  id = ?
                    """, event.paymentId(), method, payment.id());
            ticketRepository.save(new Ticket(bookingRepository.getReferenceById(payment.bookingId()),
                    newTicketCode()));
        } else {
            // Booking already EXPIRED / CANCELLED / CONFIRMED by another payment: money in, seats not ours
            jdbc.update("""
                    UPDATE payments SET status = 'REFUND_PENDING', gateway_payment_id = ?, method = ?, updated_at = now()
                    WHERE  id = ?
                    """, event.paymentId(), method, payment.id());
        }
    }

    // Steps 3 + 4
    private void onFailure(LockedPayment payment) {
        if (!payment.status().equals("INITIATED")) {
            log.info("Ignoring failure for payment {} (already {})", payment.id(), payment.status());
            return;
        }
        jdbc.update("UPDATE payments SET status = 'FAILED', updated_at = now() WHERE id = ?", payment.id());
    }

    // Step 6
    private void onRefund(LockedPayment payment) {
        switch (payment.status()) {
            case "REFUND_PENDING" -> jdbc.update(
                    "UPDATE payments SET status = 'REFUNDED', updated_at = now() WHERE id = ?", payment.id());
            case "REFUNDED" -> log.info("Duplicate refund event for payment {}", payment.id());
            default -> log.error("Refund event for payment {} in status {}: investigate",
                    payment.id(), payment.status());
        }
    }

    /** 24 random bytes → 32 URL-safe chars: the QR payload. Unguessable, unlike a sequence. */
    private static String newTicketCode() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}