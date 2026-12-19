package com.bharat.ticketbook.booking;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record HoldResponse(UUID bookingId, BookingStatus status, Instant expiresAt,
                           BigDecimal totalAmount, List<Long> showSeatIds) {
}