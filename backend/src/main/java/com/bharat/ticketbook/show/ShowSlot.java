package com.bharat.ticketbook.show;

import java.time.Instant;

public record ShowSlot(Long showId, Instant startTime, Long screenId, String screenName) {
}