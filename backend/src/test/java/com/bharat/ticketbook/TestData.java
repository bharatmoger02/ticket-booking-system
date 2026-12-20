package com.bharat.ticketbook;

import com.bharat.ticketbook.catalog.*;
import com.bharat.ticketbook.show.Show;
import com.bharat.ticketbook.show.ShowRepository;
import com.bharat.ticketbook.show.ShowSeat;
import com.bharat.ticketbook.show.ShowSeatRepository;
import com.bharat.ticketbook.user.User;
import com.bharat.ticketbook.user.UserRepository;
import com.bharat.ticketbook.user.UserRole;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Builds test data in one call. Names get a random suffix, so it can be called many times per test. */
@Component
@RequiredArgsConstructor
public class TestData {

    public record ShowFixture(Long showId, List<Long> showSeatIds) {}

    private final CityRepository cityRepository;
    private final VenueRepository venueRepository;
    private final ScreenRepository screenRepository;
    private final SeatRepository seatRepository;
    private final MovieRepository movieRepository;
    private final ShowRepository showRepository;
    private final ShowSeatRepository showSeatRepository;
    private final UserRepository userRepository;
    private final JdbcTemplate jdbc;

    /** A show in 2030 with {@code seatCount} SILVER seats in row A, each at {@code price}. */
    public ShowFixture showWithSeats(int seatCount, String price) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        City city = cityRepository.save(new City("City " + suffix, "State"));
        Venue venue = venueRepository.save(new Venue("Venue " + suffix, "Address", city));
        Screen screen = screenRepository.save(new Screen("Screen 1", venue));
        Movie movie = movieRepository.save(new Movie("Movie " + suffix, 150, "Hindi", "Drama", "UA",
                null, LocalDate.of(2029, 1, 1)));
        Show show = showRepository.save(new Show(movie, screen, Instant.parse("2030-01-10T12:30:00Z")));

        List<Long> ids = new ArrayList<>();
        for (int n = 1; n <= seatCount; n++) {
            Seat seat = seatRepository.save(new Seat(screen, "A", n, SeatType.SILVER));
            ids.add(showSeatRepository.save(new ShowSeat(show, seat, new BigDecimal(price))).getId());
        }
        return new ShowFixture(show.getId(), ids);
    }

    public UUID customer() {
        String email = "user-" + UUID.randomUUID() + "@example.com";
        return userRepository.save(new User("Test", email, "{noop}x", null, UserRole.CUSTOMER)).getId();
    }

    /** Pretends a hold was made 20 minutes ago, so its 10 minutes are over. */
    public void backdate(UUID bookingId) {
        jdbc.update("""
                UPDATE bookings
                SET created_at = now() - interval '20 minutes', expires_at = now() - interval '10 minutes'
                WHERE id = ?
                """, bookingId);
    }

    public String bookingStatus(UUID bookingId) {
        return jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, bookingId);
    }

    public String seatStatus(Long showSeatId) {
        return jdbc.queryForObject("SELECT status FROM show_seats WHERE id = ?", String.class, showSeatId);
    }

    /** For tests that commit for real (not @Transactional). */
    public void deleteEverything() {
        jdbc.execute("""
                TRUNCATE booking_seats, bookings, show_seats, show_pricing, shows,
                         seats, screens, venues, cities, movies, users CASCADE
                """);
    }
}