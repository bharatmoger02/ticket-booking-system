package com.bharat.ticketbook.show;

import com.bharat.ticketbook.catalog.MovieResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** Customer browsing: which movies play in a city, and when. */
@RestController
@RequiredArgsConstructor
public class ShowBrowseController {

    private final ShowQueryService showQueryService;

    @GetMapping("/api/cities/{cityId}/movies")
    public List<MovieResponse> moviesInCity(@PathVariable Long cityId) {
        return showQueryService.moviesInCity(cityId);
    }

    @GetMapping("/api/movies/{movieId}/shows")
    public List<VenueShows> showsForMovie(
            @PathVariable Long movieId,
            @RequestParam Long cityId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return showQueryService.showsForMovie(movieId, cityId, date);
    }
}