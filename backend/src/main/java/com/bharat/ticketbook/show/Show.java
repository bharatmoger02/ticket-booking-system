package com.bharat.ticketbook.show;

import com.bharat.ticketbook.catalog.Movie;
import com.bharat.ticketbook.catalog.Screen;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Duration;
import java.time.Instant;

@Entity
@Table(name = "shows")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Show {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "shows_seq_gen")
    @SequenceGenerator(name = "shows_seq_gen", sequenceName = "shows_seq", allocationSize = 50)
    private Long id;

    @Column(nullable = false)
    private Instant startTime;

    @Column(nullable = false)
    private Instant endTime;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "movie_id", nullable = false)
    private Movie movie;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "screen_id", nullable = false)
    private Screen screen;

    public Show(Movie movie, Screen screen, Instant startTime) {
        this.movie = movie;
        this.screen = screen;
        this.startTime = startTime;
        this.endTime = startTime.plus(Duration.ofMinutes(
                movie.getDurationMinutes() + screen.getCleaningBufferMinutes()));
    }
}