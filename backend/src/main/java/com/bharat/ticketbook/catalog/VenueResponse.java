package com.bharat.ticketbook.catalog;

public record VenueResponse(Long id, String name, String address, Long cityId) {

    public static VenueResponse from(Venue venue) {
        return new VenueResponse(venue.getId(), venue.getName(), venue.getAddress(), venue.getCity().getId());
    }
}