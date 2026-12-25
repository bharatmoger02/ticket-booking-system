package com.bharat.ticketbook.catalog;

import java.util.Set;

/** A screen as the admin pages list it. No seat types = it has no seat layout yet. */
public record ScreenListItem(Long id, String name, Integer cleaningBufferMinutes, Long venueId, String venueName, String cityName, Set<SeatType> seatTypes) {
}