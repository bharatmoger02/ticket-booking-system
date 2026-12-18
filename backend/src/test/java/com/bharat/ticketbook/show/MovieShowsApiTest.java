package com.bharat.ticketbook.show;

import com.bharat.ticketbook.IntegrationTest;
import com.bharat.ticketbook.catalog.*;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@AutoConfigureMockMvc
@Transactional
class MovieShowsApiTest {

    @Autowired MockMvc mockMvc;
    @Autowired EntityManager em;
    @Autowired CityRepository cityRepository;
    @Autowired VenueRepository venueRepository;
    @Autowired ScreenRepository screenRepository;
    @Autowired MovieRepository movieRepository;
    @Autowired ShowRepository showRepository;

    private Long puneId;
    private Long movieId;

    @BeforeEach
    void setUp() {
        City pune = cityRepository.save(new City("Pune", "Maharashtra"));
        City nagpur = cityRepository.save(new City("Nagpur", "Maharashtra"));
        puneId = pune.getId();

        Screen pvr = screenRepository.save(new Screen("Audi 1",
                venueRepository.save(new Venue("PVR Phoenix", "Viman Nagar", pune))));
        Screen inox = screenRepository.save(new Screen("Screen 2",
                venueRepository.save(new Venue("INOX Amanora", "Hadapsar", pune))));
        Screen nagpurScreen = screenRepository.save(new Screen("Audi 1",
                venueRepository.save(new Venue("Cinepolis", "Sitabuldi", nagpur))));

        Movie movie = movieRepository.save(new Movie("Test Movie", 150, "Hindi", "Drama", "UA",
                null, LocalDate.of(2029, 1, 1)));
        Movie nagpurOnly = movieRepository.save(new Movie("Nagpur Only", 120, "Marathi", "Drama", "U",
                null, LocalDate.of(2029, 1, 1)));
        movieId = movie.getId();

        show(movie, pvr, "2030-01-10T18:00:00+05:30");          // 10 Jan evening
        show(movie, pvr, "2030-01-11T00:30:00+05:30");          // late night: 10 Jan in UTC, 11 Jan in India
        show(movie, inox, "2030-01-10T21:00:00+05:30");         // 10 Jan, other venue
        show(movie, nagpurScreen, "2030-01-10T18:00:00+05:30"); // other city
        show(nagpurOnly, nagpurScreen, "2030-01-11T18:00:00+05:30");

        em.flush();
        em.clear();
    }

    private void show(Movie movie, Screen screen, String start) {
        showRepository.save(new Show(movie, screen, OffsetDateTime.parse(start).toInstant()));
    }

    private ResultActions shows(String date) throws Exception {
        return mockMvc.perform(get("/api/movies/" + movieId + "/shows")
                .param("cityId", puneId.toString())
                .param("date", date));
    }

    @Test
    void showsOnALocalDayAreGroupedByVenue() throws Exception {
        shows("2030-01-10")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))                      // Nagpur not included
                .andExpect(jsonPath("$[0].venueName").value("INOX Amanora"))     // ordered by venue name
                .andExpect(jsonPath("$[0].shows.length()").value(1))
                .andExpect(jsonPath("$[1].venueName").value("PVR Phoenix"))
                .andExpect(jsonPath("$[1].shows.length()").value(1))             // the 00:30 show is NOT here
                .andExpect(jsonPath("$[1].shows[0].startTime").value("2030-01-10T12:30:00Z"));
    }

    @Test
    void lateNightShowBelongsToTheNextLocalDay() throws Exception {
        shows("2030-01-11")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].venueName").value("PVR Phoenix"))
                .andExpect(jsonPath("$[0].shows[0].startTime").value("2030-01-10T19:00:00Z"));   // UTC date is the 10th
    }

    @Test
    void dayWithoutShowsIsAnEmptyList() throws Exception {
        shows("2030-02-01")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void listingUsesAConstantNumberOfQueries() throws Exception {
        Statistics stats = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        stats.clear();

        shows("2030-01-10").andExpect(status().isOk());

        // 2 existence checks + 1 query with join fetch
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(3);
    }

    @Test
    void moviesInCityListsEachMovieOnceAndOnlyThatCity() throws Exception {
        mockMvc.perform(get("/api/cities/" + puneId + "/movies"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))                      // 3 Pune shows, 1 movie
                .andExpect(jsonPath("$[0].title").value("Test Movie"));          // "Nagpur Only" not listed
    }

    @Test
    void badRequestsAreRejected() throws Exception {
        mockMvc.perform(get("/api/movies/" + movieId + "/shows"))                // cityId missing
                .andExpect(status().isBadRequest());
        shows("2030-13-45").andExpect(status().isBadRequest());                  // not a date
        mockMvc.perform(get("/api/movies/999999/shows").param("cityId", puneId.toString()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/cities/999999/movies"))
                .andExpect(status().isNotFound());
    }
}