package com.bharat.ticketbook.catalog;

public record ScreenResponse(Long id, String name, Integer cleaningBufferMinutes, Long venueId) {

    public static ScreenResponse from(Screen screen) {
        return new ScreenResponse(screen.getId(), screen.getName(),
                screen.getCleaningBufferMinutes(), screen.getVenue().getId());
    }
}