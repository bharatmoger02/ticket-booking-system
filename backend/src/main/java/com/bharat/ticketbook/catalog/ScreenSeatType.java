package com.bharat.ticketbook.catalog;

/** "This screen has seats of this type." Filled directly by a JPQL query. */
public record ScreenSeatType(Long screenId, SeatType seatType) {
}