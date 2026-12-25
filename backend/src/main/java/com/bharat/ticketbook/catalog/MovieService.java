package com.bharat.ticketbook.catalog;

import com.bharat.ticketbook.common.error.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Sort;
import java.util.List;

@Service
@RequiredArgsConstructor
public class MovieService {

    private final MovieRepository movieRepository;

    @Transactional(readOnly = true)
    public MovieResponse get(Long id) {
        return MovieResponse.from(find(id));
    }

    @Transactional
    public MovieResponse create(MovieRequest r) {
        Movie movie = new Movie(r.title(), r.durationMinutes(), r.language(), r.genre(),
                r.certificate(), r.posterUrl(), r.releaseDate());
        return MovieResponse.from(movieRepository.saveAndFlush(movie));
    }

    @Transactional
    public MovieResponse update(Long id, MovieRequest r) {
        Movie movie = find(id);
        movie.setTitle(r.title());
        movie.setDurationMinutes(r.durationMinutes());
        movie.setLanguage(r.language());
        movie.setGenre(r.genre());
        movie.setCertificate(r.certificate());
        movie.setPosterUrl(r.posterUrl());
        movie.setReleaseDate(r.releaseDate());
        movieRepository.flush();
        return MovieResponse.from(movie);
    }

    @Transactional(readOnly = true)
    public List<MovieResponse> list() {
        return movieRepository.findAll(Sort.by("title")).stream().map(MovieResponse::from).toList();
    }

    private Movie find(Long id) {
        return movieRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Movie not found"));
    }
}