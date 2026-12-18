package com.bharat.ticketbook.show;

import java.time.Instant;

public record ShowDetailsResponse(
        Long id,
        Instant startTime,
        Instant movieEndsAt,
        Long movieId, String movieTitle, String language, String certificate, Integer durationMinutes,
        Long screenId, String screenName,
        Long venueId, String venueName, String venueAddress,
        Long cityId, String cityName
) {
    public static ShowDetailsResponse from(Show show) {
        var movie = show.getMovie();
        var screen = show.getScreen();
        var venue = screen.getVenue();
        var city = venue.getCity();
        return new ShowDetailsResponse(
                show.getId(),
                show.getStartTime(),
                show.getStartTime().plusSeconds(movie.getDurationMinutes() * 60L),
                movie.getId(), movie.getTitle(), movie.getLanguage(), movie.getCertificate(), movie.getDurationMinutes(),
                screen.getId(), screen.getName(),
                venue.getId(), venue.getName(), venue.getAddress(),
                city.getId(), city.getName());
    }
}