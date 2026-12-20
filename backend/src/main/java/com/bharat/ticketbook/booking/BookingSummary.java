package com.bharat.ticketbook.booking;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** One booking as listed in "my bookings". Filled directly by a JPQL query. */
public record BookingSummary(
        UUID bookingId,
        BookingStatus status,
        BigDecimal totalAmount,
        Instant createdAt,
        Instant expiresAt,
        Long showId,
        Instant showStartTime,
        String movieTitle,
        String venueName
) {
}