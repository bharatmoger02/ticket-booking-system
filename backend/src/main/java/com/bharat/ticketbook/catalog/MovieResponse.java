package com.bharat.ticketbook.catalog;

import java.time.LocalDate;

public record MovieResponse(Long id, String title, Integer durationMinutes, String language,
                            String genre, String certificate, String posterUrl, LocalDate releaseDate) {

    public static MovieResponse from(Movie m) {
        return new MovieResponse(m.getId(), m.getTitle(), m.getDurationMinutes(), m.getLanguage(),
                m.getGenre(), m.getCertificate(), m.getPosterUrl(), m.getReleaseDate());
    }
}