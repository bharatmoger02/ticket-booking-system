package com.bharat.ticketbook.booking;

import com.bharat.ticketbook.common.error.ConflictException;
import com.bharat.ticketbook.common.error.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Cancelling a booking (design doc §3.5). For now only PENDING bookings. */
@Service
@RequiredArgsConstructor
public class BookingCancellationService {

    private final JdbcTemplate jdbc;

    @Transactional
    public void cancel(UUID userId, UUID bookingId) {
        // Compare-and-set: owner check and status check in the same statement
        int changed = jdbc.update("""
                UPDATE bookings SET status = 'CANCELLED', version = version + 1
                WHERE  id = ? AND user_id = ? AND status = 'PENDING'
                """, bookingId, userId);

        if (changed == 0) {
            throw explainWhyNot(userId, bookingId);
        }

        // Only the winner releases the seats, in the same transaction
        jdbc.update("""
                UPDATE show_seats SET status = 'AVAILABLE', booking_id = NULL
                WHERE  booking_id = ? AND status = 'HELD'
                """, bookingId);
    }

    /** 0 rows changed: either not this user's booking (404), or no longer PENDING (409). */
    private RuntimeException explainWhyNot(UUID userId, UUID bookingId) {
        List<String> status = jdbc.queryForList(
                "SELECT status FROM bookings WHERE id = ? AND user_id = ?", String.class, bookingId, userId);
        if (status.isEmpty()) {
            return new NotFoundException("Booking not found");
        }
        return switch (status.getFirst()) {
            case "CONFIRMED" -> new ConflictException("This booking is already paid. Cancelling paid bookings is not available yet.");
            case "EXPIRED" -> new ConflictException("This booking has already expired");
            case "CANCELLED" -> new ConflictException("This booking is already cancelled");
            default -> new ConflictException("This booking can no longer be cancelled");
        };
    }
}