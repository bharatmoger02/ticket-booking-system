package com.bharat.ticketbook.ticket;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CheckInResponse(UUID ticketId, UUID bookingId, String movieTitle, String screenName,
                              Instant startTime, Instant checkedInAt, List<String> seats) {
}