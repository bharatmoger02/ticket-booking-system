package com.bharat.ticketbook.show;

import com.bharat.ticketbook.catalog.SeatType;

import java.math.BigDecimal;

/** One seat in a show's seat map. Filled directly by a JPQL query (no entities). */
public record SeatMapEntry(
        Long showSeatId,
        String rowLabel,
        Integer seatNumber,
        SeatType seatType,
        BigDecimal price,
        ShowSeatStatus status
) {
}