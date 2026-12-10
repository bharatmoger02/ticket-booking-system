package com.bharat.ticketbook.show;

import com.bharat.ticketbook.SqlStates;
import com.bharat.ticketbook.TestcontainersConfiguration;
import com.bharat.ticketbook.catalog.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
@Import(TestcontainersConfiguration.class)
class ShowConstraintsTest {

    @Autowired CityRepository cityRepository;
    @Autowired VenueRepository venueRepository;
    @Autowired ScreenRepository screenRepository;
    @Autowired SeatRepository seatRepository;
    @Autowired MovieRepository movieRepository;
    @Autowired ShowRepository showRepository;
    @Autowired ShowSeatRepository showSeatRepository;
    @Autowired JdbcTemplate jdbcTemplate;

    // 120-min movie + 15-min buffer => each show occupies the screen for 135 minutes
    private static final Instant TEN_AM = Instant.parse("2030-01-01T10:00:00Z");

    private Screen screen;
    private Seat seat;
    private Movie movie;

    @BeforeEach
    void setUp() {
        City city = cityRepository.save(new City("Pune", "Maharashtra"));
        Venue venue = venueRepository.save(new Venue("Test Cinema", "MG Road", city));
        screen = screenRepository.save(new Screen("Audi 1", venue));
        seat = seatRepository.save(new Seat(screen, "A", 1, SeatType.GOLD));
        movie = movieRepository.save(new Movie(
                "Test Movie", 120, "Hindi", "Drama", "UA", null, LocalDate.of(2030, 1, 1)));
    }

    @Test
    void overlappingShowOnSameScreenIsRejected() {
        showRepository.saveAndFlush(new Show(movie, screen, TEN_AM));          // 10:00–12:15

        Show overlapping = new Show(movie, screen, TEN_AM.plus(Duration.ofHours(2)));  // 12:00 start

        assertThatThrownBy(() -> showRepository.saveAndFlush(overlapping))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(ex -> assertThat(SqlStates.of(ex)).isEqualTo(SqlStates.EXCLUSION_VIOLATION));
    }

    @Test
    void backToBackShowsAreAllowed() {
        showRepository.saveAndFlush(new Show(movie, screen, TEN_AM));                       // ends 12:15
        showRepository.saveAndFlush(new Show(movie, screen, TEN_AM.plus(Duration.ofMinutes(135))));  // starts 12:15

        assertThat(showRepository.count()).isEqualTo(2);
    }

    @Test
    void heldSeatWithoutBookingIsRejected() {
        Show show = showRepository.save(new Show(movie, screen, TEN_AM));
        ShowSeat showSeat = showSeatRepository.saveAndFlush(
                new ShowSeat(show, seat, new BigDecimal("250.00")));

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE show_seats SET status = 'HELD' WHERE id = ?", showSeat.getId()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(ex -> assertThat(SqlStates.of(ex)).isEqualTo(SqlStates.CHECK_VIOLATION));
    }
}