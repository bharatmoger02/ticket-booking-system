package com.bharat.ticketbook.booking;

import com.bharat.ticketbook.IntegrationTest;
import com.bharat.ticketbook.catalog.*;
import com.bharat.ticketbook.show.Show;
import com.bharat.ticketbook.show.ShowRepository;
import com.bharat.ticketbook.show.ShowSeat;
import com.bharat.ticketbook.show.ShowSeatRepository;
import com.bharat.ticketbook.user.User;
import com.bharat.ticketbook.user.UserRepository;
import com.bharat.ticketbook.user.UserRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class HoldExpiryTest {

    @Autowired JdbcTemplate jdbc;
    @Autowired HoldService holdService;
    @Autowired HoldExpiryService holdExpiryService;
    @Autowired CityRepository cityRepository;
    @Autowired VenueRepository venueRepository;
    @Autowired ScreenRepository screenRepository;
    @Autowired SeatRepository seatRepository;
    @Autowired MovieRepository movieRepository;
    @Autowired ShowRepository showRepository;
    @Autowired ShowSeatRepository showSeatRepository;
    @Autowired UserRepository userRepository;

    private Long showId;
    private final List<Long> seatIds = new ArrayList<>();   // 10 show_seats, all SILVER 250

    @BeforeEach
    void setUp() {
        City city = cityRepository.save(new City("Pune", "Maharashtra"));
        Venue venue = venueRepository.save(new Venue("PVR Phoenix", "Viman Nagar", city));
        Screen screen = screenRepository.save(new Screen("Audi 1", venue));
        Movie movie = movieRepository.save(new Movie("Test Movie", 150, "Hindi", "Drama", "UA",
                null, LocalDate.of(2029, 1, 1)));
        Show show = showRepository.save(new Show(movie, screen, Instant.parse("2030-01-10T12:30:00Z")));
        showId = show.getId();
        for (int n = 1; n <= 10; n++) {
            Seat seat = seatRepository.save(new Seat(screen, "A", n, SeatType.SILVER));
            seatIds.add(showSeatRepository.save(new ShowSeat(show, seat, new BigDecimal("250.00"))).getId());
        }
    }

    @AfterEach
    void cleanUp() {
        jdbc.execute("""
                TRUNCATE booking_seats, bookings, show_seats, show_pricing, shows,
                         seats, screens, venues, cities, movies, users CASCADE
                """);
    }

    private UUID newUser() {
        String email = "user-" + UUID.randomUUID() + "@example.com";
        return userRepository.save(new User("Test", email, "{noop}x", null, UserRole.CUSTOMER)).getId();
    }

    /** A real hold, created through the service. */
    private UUID hold(int... seatIndexes) {
        List<Long> ids = new ArrayList<>();
        for (int i : seatIndexes) ids.add(seatIds.get(i));
        return holdService.hold(newUser(), showId, new HoldRequest(ids)).bookingId();
    }

    /** Pretends the hold was made 20 minutes ago, so its 10 minutes are over. */
    private void backdate(UUID bookingId) {
        jdbc.update("""
                UPDATE bookings
                SET created_at = now() - interval '20 minutes', expires_at = now() - interval '10 minutes'
                WHERE id = ?
                """, bookingId);
    }

    private String bookingStatus(UUID id) {
        return jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, id);
    }

    private String seatStatus(int index) {
        return jdbc.queryForObject("SELECT status FROM show_seats WHERE id = ?", String.class, seatIds.get(index));
    }

    @Test
    void expiredHoldReleasesItsSeats() {
        UUID booking = hold(0, 1);
        backdate(booking);

        assertThat(holdExpiryService.expireBatch(200)).isEqualTo(1);

        assertThat(bookingStatus(booking)).isEqualTo("EXPIRED");
        assertThat(seatStatus(0)).isEqualTo("AVAILABLE");
        assertThat(seatStatus(1)).isEqualTo("AVAILABLE");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM show_seats WHERE booking_id = ?", Integer.class, booking))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM booking_seats WHERE booking_id = ?", Integer.class, booking))
                .isEqualTo(2);                                              // the ledger stays
    }

    @Test
    void holdStillWithinItsTimeIsLeftAlone() {
        UUID booking = hold(0);

        assertThat(holdExpiryService.expireBatch(200)).isZero();
        assertThat(bookingStatus(booking)).isEqualTo("PENDING");
        assertThat(seatStatus(0)).isEqualTo("HELD");
    }

    @Test
    void runningTwiceChangesNothingTheSecondTime() {
        backdate(hold(0));

        assertThat(holdExpiryService.expireBatch(200)).isEqualTo(1);
        assertThat(holdExpiryService.expireBatch(200)).isZero();
    }

    @Test
    void releasedSeatCanBeHeldAgain() {
        backdate(hold(0));
        holdExpiryService.expireBatch(200);

        UUID second = hold(0);                                              // would be 409 without the release
        assertThat(bookingStatus(second)).isEqualTo("PENDING");
    }

    @Test
    void batchLimitIsRespected() {
        for (int i = 0; i < 5; i++) backdate(hold(i));

        assertThat(holdExpiryService.expireBatch(3)).isEqualTo(3);
        assertThat(holdExpiryService.expireBatch(3)).isEqualTo(2);         // the rest on the next run
    }

    @Test
    void twoInstancesInParallelExpireEachHoldExactlyOnce() throws Exception {
        for (int i = 0; i < 10; i++) backdate(hold(i));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch startSignal = new CountDownLatch(1);
        Callable<Integer> instance = () -> {
            startSignal.await();
            int total = 0, n;
            while ((n = holdExpiryService.expireBatch(2)) > 0) total += n;    // small batches: more overlap
            return total;
        };
        Future<Integer> a = pool.submit(instance);
        Future<Integer> b = pool.submit(instance);
        startSignal.countDown();

        int expiredByA = a.get(30, TimeUnit.SECONDS);
        int expiredByB = b.get(30, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(expiredByA + expiredByB).isEqualTo(10);                  // none twice, none missed
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM show_seats WHERE status = 'AVAILABLE'", Integer.class))
                .isEqualTo(10);
    }
}