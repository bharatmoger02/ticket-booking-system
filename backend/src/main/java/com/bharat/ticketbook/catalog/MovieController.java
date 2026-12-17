package com.bharat.ticketbook.catalog;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/movies")
@RequiredArgsConstructor
public class MovieController {

    private final MovieService movieService;

    @GetMapping("/{movieId}")
    public MovieResponse get(@PathVariable Long movieId) {
        return movieService.get(movieId);
    }
}