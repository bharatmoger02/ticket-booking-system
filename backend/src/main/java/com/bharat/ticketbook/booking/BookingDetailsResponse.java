package com.bharat.ticketbook.booking;

import java.util.List;

public record BookingDetailsResponse(BookingSummary booking, List<BookedSeat> seats) {
}