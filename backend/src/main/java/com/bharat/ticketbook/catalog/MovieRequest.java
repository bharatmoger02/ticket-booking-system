package com.bharat.ticketbook.catalog;

import jakarta.validation.constraints.*;
import org.hibernate.validator.constraints.URL;

import java.time.LocalDate;

public record MovieRequest(
        @NotBlank @Size(max = 255) String title,
        @NotNull @Min(1) @Max(600) Integer durationMinutes,
        @NotBlank @Size(max = 50) String language,
        @NotBlank @Size(max = 50) String genre,
        @NotNull @Pattern(regexp = "U|UA|UA 7\\+|UA 13\\+|UA 16\\+|A|S",
                message = "must be one of U, UA, UA 7+, UA 13+, UA 16+, A, S") String certificate,
        @Size(max = 2048) @URL(regexp = "^https?://.*", message = "must be an http(s) URL") String posterUrl,
        @NotNull LocalDate releaseDate
) {
    public MovieRequest {
        title = strip(title);
        language = strip(language);
        genre = strip(genre);
        certificate = strip(certificate);
        posterUrl = strip(posterUrl);
        if (posterUrl != null && posterUrl.isEmpty()) {
            posterUrl = null;          // the DB rejects '' (chk_movies_poster_not_blank)
        }
    }

    private static String strip(String value) {
        return value == null ? null : value.strip();
    }
}