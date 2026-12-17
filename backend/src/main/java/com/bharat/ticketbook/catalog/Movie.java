package com.bharat.ticketbook.catalog;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Entity
@Table(name = "movies")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Movie {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "movies_seq_gen")
    @SequenceGenerator(name = "movies_seq_gen", sequenceName = "movies_seq", allocationSize = 50)
    @Setter(AccessLevel.NONE)
    private Long id;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(nullable = false)
    private Integer durationMinutes;

    @Column(nullable = false, length = 50)
    private String language;

    @Column(nullable = false, length = 50)
    private String genre;

    @Column(nullable = false, length = 10)
    private String certificate;

    @Column(length = 2048)
    private String posterUrl;

    @Column(nullable = false)
    private LocalDate releaseDate;

    public Movie(String title, Integer durationMinutes, String language, String genre, String certificate, String posterUrl, LocalDate releaseDate) {
        this.title = title;
        this.durationMinutes = durationMinutes;
        this.language = language;
        this.genre = genre;
        this.certificate = certificate;
        this.posterUrl = posterUrl;
        this.releaseDate = releaseDate;
    }
}