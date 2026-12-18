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
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@AutoConfigureMockMvc
@Transactional
class ShowBrowsingApiTest {

    @Autowired MockMvc mockMvc;
    @Autowired EntityManager em;
    @Autowired CityRepository cityRepository;
    @Autowired VenueRepository venueRepository;
    @Autowired ScreenRepository screenRepository;
    @Autowired SeatRepository seatRepository;
    @Autowired MovieRepository movieRepository;
    @Autowired ShowRepository showRepository;
    @Autowired ShowSeatRepository showSeatRepository;

    private Long showId;

    @BeforeEach
    void setUp() {
        City city = cityRepository.save(new City("Pune", "Maharashtra"));
        Venue venue = venueRepository.save(new Venue("PVR Phoenix", "Viman Nagar", city));
        Screen screen = screenRepository.save(new Screen("Audi 1", venue));
        Movie movie = movieRepository.save(new Movie("Test Movie", 150, "Hindi", "Drama", "UA",
                null, LocalDate.of(2029, 1, 1)));

        // Saved deliberately out of order: AA, B, A
        List<Seat> seats = new ArrayList<>();
        for (int n = 1; n <= 2; n++) seats.add(new Seat(screen, "AA", n, SeatType.RECLINER));
        for (int n = 3; n >= 1; n--) seats.add(new Seat(screen, "B", n, SeatType.SILVER));
        for (int n = 1; n <= 3; n++) seats.add(new Seat(screen, "A", n, SeatType.SILVER));
        seatRepository.saveAll(seats);

        Show show = showRepository.save(new Show(movie, screen, Instant.parse("2030-01-10T12:30:00Z")));
        seats.forEach(seat -> showSeatRepository.save(new ShowSeat(show, seat,
                seat.getSeatType() == SeatType.RECLINER ? new BigDecimal("600") : new BigDecimal("250"))));
        showId = show.getId();

        // Write everything, then empty Hibernate's cache, so the requests must really query the DB
        em.flush();
        em.clear();
    }

    private Statistics statistics() {
        Statistics stats = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        return stats;
    }

    @Test
    void seatMapIsSortedLikeACinema() throws Exception {
        mockMvc.perform(get("/api/shows/" + showId + "/seats"))       // no token: public
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(8))
                .andExpect(jsonPath("$[0].rowLabel").value("A"))
                .andExpect(jsonPath("$[0].seatNumber").value(1))
                .andExpect(jsonPath("$[3].rowLabel").value("B"))
                .andExpect(jsonPath("$[6].rowLabel").value("AA"))         // after B, not between A and B
                .andExpect(jsonPath("$[6].seatType").value("RECLINER"))
                .andExpect(jsonPath("$[0].status").value("AVAILABLE"))
                .andExpect(jsonPath("$[0].showSeatId").isNumber());
    }

    @Test
    void seatMapUsesAConstantNumberOfQueries() throws Exception {
        Statistics stats = statistics();

        mockMvc.perform(get("/api/shows/" + showId + "/seats")).andExpect(status().isOk());

        // existsById + the projection. With N+1 it would be 1 + 8 here, and 1 + 150 for a real screen.
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(2);
    }

    @Test
    void showDetailsInOneQuery() throws Exception {
        Statistics stats = statistics();

        mockMvc.perform(get("/api/shows/" + showId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.movieTitle").value("Test Movie"))
                .andExpect(jsonPath("$.venueName").value("PVR Phoenix"))
                .andExpect(jsonPath("$.cityName").value("Pune"))
                .andExpect(jsonPath("$.startTime").value("2030-01-10T12:30:00Z"))
                .andExpect(jsonPath("$.movieEndsAt").value("2030-01-10T15:00:00Z"))   // + 150, no buffer
                .andExpect(jsonPath("$.endTime").doesNotExist());

        assertThat(stats.getPrepareStatementCount()).isEqualTo(1);
    }

    @Test
    void unknownShowIs404() throws Exception {
        mockMvc.perform(get("/api/shows/999999")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/shows/999999/seats"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Show not found"));
    }
}