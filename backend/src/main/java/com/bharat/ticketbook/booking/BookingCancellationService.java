package com.bharat.ticketbook.booking;

import com.bharat.ticketbook.common.error.ConflictException;
import com.bharat.ticketbook.common.error.NotFoundException;
import com.bharat.ticketbook.config.BookingProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/** Cancelling a booking (design doc §3.5): PENDING any time, CONFIRMED until the cutoff before the show. */
@Service
@RequiredArgsConstructor
public class BookingCancellationService {

    private final JdbcTemplate jdbc;
    private final BookingProperties bookingProperties;

    @Transactional
    public void cancel(UUID userId, UUID bookingId) {
        if (cancelPending(userId, bookingId) || cancelConfirmed(userId, bookingId)) {
            return;
        }
        throw explainWhyNot(userId, bookingId);
    }

    /** Unchanged from step 3. Locks only the booking: no payment involved, so no lock-order question. */
    private boolean cancelPending(UUID userId, UUID bookingId) {
        int changed = jdbc.update("""
                UPDATE bookings SET status = 'CANCELLED', version = version + 1
                WHERE  id = ? AND user_id = ? AND status = 'PENDING'
                """, bookingId, userId);
        if (changed == 0) {
            return false;
        }
        jdbc.update("""
                UPDATE show_seats SET status = 'AVAILABLE', booking_id = NULL
                WHERE  booking_id = ? AND status = 'HELD'
                """, bookingId);
        return true;
    }

    private boolean cancelConfirmed(UUID userId, UUID bookingId) {
        // 1. Lock order payment → booking, exactly like the webhook (§3.4). Owner check rides along in the join
        List<UUID> payment = jdbc.queryForList("""
                SELECT p.id FROM payments p
                JOIN   bookings b ON b.id = p.booking_id
                WHERE  p.booking_id = ? AND b.user_id = ? AND p.status = 'SUCCESS'
                FOR UPDATE OF p
                """, UUID.class, bookingId, userId);
        if (payment.isEmpty()) {
            return false;                      // not confirmed, not this user's, or already cancelled
        }

        // 2. Compare-and-set, cutoff included in the same statement
        OffsetDateTime showMustStartAfter = OffsetDateTime.now(ZoneOffset.UTC)
                .plus(bookingProperties.cancellationCutoff());
        int changed = jdbc.update("""
                UPDATE bookings b SET status = 'CANCELLED', version = b.version + 1
                FROM   shows s
                WHERE  b.id = ? AND b.status = 'CONFIRMED'
                  AND  s.id = b.show_id AND s.start_time > ?
                """, bookingId, showMustStartAfter);
        if (changed == 0) {
            return false;                      // past the cutoff: explainWhyNot says so
        }

        // 3. Seats can be sold again
        jdbc.update("""
                UPDATE show_seats SET status = 'AVAILABLE', booking_id = NULL
                WHERE  booking_id = ? AND status = 'BOOKED'
                """, bookingId);

        // 4. Void the ticket. A USED ticket must never be refunded: throwing rolls back steps 2–3 too
        int voided = jdbc.update("""
                UPDATE tickets SET status = 'VOID'
                WHERE  booking_id = ? AND status = 'ACTIVE'
                """, bookingId);
        if (voided != 1) {
            throw new ConflictException("This ticket has already been used and cannot be cancelled");
        }

        // 5. Hand the money to the refund worker (5c)
        jdbc.update("""
                UPDATE payments SET status = 'REFUND_PENDING', updated_at = now()
                WHERE  id = ?
                """, payment.getFirst());
        return true;
    }

    /** 0 rows changed: either not this user's booking (404), or a state that cannot be cancelled (409). */
    private RuntimeException explainWhyNot(UUID userId, UUID bookingId) {
        List<String> status = jdbc.queryForList(
                "SELECT status FROM bookings WHERE id = ? AND user_id = ?", String.class, bookingId, userId);
        if (status.isEmpty()) {
            return new NotFoundException("Booking not found");
        }
        return switch (status.getFirst()) {
            case "CONFIRMED" -> new ConflictException("Cancellation closes "
                    + bookingProperties.cancellationCutoff().toHours() + " hours before the show starts");
            case "EXPIRED" -> new ConflictException("This booking has already expired");
            case "CANCELLED" -> new ConflictException("This booking is already cancelled");
            default -> new ConflictException("This booking can no longer be cancelled");
        };
    }
}