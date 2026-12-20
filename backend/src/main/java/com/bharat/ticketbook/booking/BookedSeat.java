package com.bharat.ticketbook.booking;

import com.bharat.ticketbook.catalog.SeatType;

import java.math.BigDecimal;

public record BookedSeat(String rowLabel, Integer seatNumber, SeatType seatType, BigDecimal pricePaid) {
}