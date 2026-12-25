package com.bharat.ticketbook.catalog;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/admin/movies")
@RequiredArgsConstructor
public class AdminMovieController {

    private final MovieService movieService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MovieResponse create(@Valid @RequestBody MovieRequest request) {
        return movieService.create(request);
    }

    @PutMapping("/{movieId}")
    public MovieResponse update(@PathVariable Long movieId, @Valid @RequestBody MovieRequest request) {
        return movieService.update(movieId, request);
    }

     @GetMapping
    public List<MovieResponse> list() {
        return movieService.list();
    }
}