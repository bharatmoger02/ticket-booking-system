package com.bharat.ticketbook.catalog;

import java.util.Map;

public record SeatLayoutResponse(Long screenId, int totalSeats, Map<SeatType, Long> seatsByType) {
}