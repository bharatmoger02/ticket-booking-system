package com.bharat.ticketbook.show;

import java.util.List;

/** One venue and the show times of a movie there, as a cinema app lists them. */
public record VenueShows(Long venueId, String venueName, String venueAddress, List<ShowSlot> shows) {
}