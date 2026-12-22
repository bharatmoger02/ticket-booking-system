package com.bharat.ticketbook.ticket;

import com.bharat.ticketbook.booking.BookingDetailsResponse;

import java.time.Instant;
import java.util.UUID;

public record TicketResponse(
        UUID ticketId,
        String code,                  // the QR payload the gate scans (§3.6)
        TicketStatus status,
        Instant issuedAt,
        Instant checkedInAt,          // null until scanned
        BookingDetailsResponse booking) {
}