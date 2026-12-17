package com.bharat.ticketbook.show;

import com.bharat.ticketbook.catalog.SeatType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

public record ShowResponse(Long id, Long movieId, Long screenId, Instant startTime, Instant endTime,
                           int totalSeats, Map<SeatType, BigDecimal> pricing) {
}