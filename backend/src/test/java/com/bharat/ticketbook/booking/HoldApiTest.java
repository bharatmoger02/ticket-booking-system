package com.bharat.ticketbook.booking;

import com.bharat.ticketbook.IntegrationTest;
import com.bharat.ticketbook.catalog.*;
import com.bharat.ticketbook.common.error.ConflictException;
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
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** NOT @Transactional: holds must really commit and roll back, and the race needs real parallel transactions. */
@IntegrationTest
@AutoConfigureMockMvc
class HoldApiTest {

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired HoldService holdService;
    @Autowired CityRepository cityRepository;
    @Autowired VenueRepository venueRepository;
    @Autowired ScreenRepository screenRepository;
    @Autowired SeatRepository seatRepository;
    @Autowired MovieRepository movieRepository;
    @Autowired ShowRepository showRepository;
    @Autowired ShowSeatRepository showSeatRepository;
    @Autowired UserRepository userRepository;

    private Long showId;
    private final List<Long> seatIds = new ArrayList<>();   // show_seats ids: A1–A3 SILVER 250, A4 RECLINER 600
    private UUID alice;
    private UUID bob;
    private Screen screen;
    private Movie movie;

    @BeforeEach
    void setUp() {
        City city = cityRepository.save(new City("Pune", "Maharashtra"));
        Venue venue = venueRepository.save(new Venue("PVR Phoenix", "Viman Nagar", city));
        screen = screenRepository.save(new Screen("Audi 1", venue));
        movie = movieRepository.save(new Movie("Test Movie", 150, "Hindi", "Drama", "UA",
                null, LocalDate.of(2029, 1, 1)));
        Show show = showRepository.save(new Show(movie, screen, Instant.parse("2030-01-10T12:30:00Z")));
        showId = show.getId();

        for (int n = 1; n <= 4; n++) {
            SeatType type = n <= 3 ? SeatType.SILVER : SeatType.RECLINER;
            Seat seat = seatRepository.save(new Seat(screen, "A", n, type));
            BigDecimal price = new BigDecimal(type == SeatType.SILVER ? "250.00" : "600.00");
            seatIds.add(showSeatRepository.save(new ShowSeat(show, seat, price)).getId());
        }
        alice = newUser("alice@example.com");
        bob = newUser("bob@example.com");
    }

    @AfterEach
    void cleanUp() {
        jdbc.execute("""
                TRUNCATE booking_seats, bookings, show_seats, show_pricing, shows,
                         seats, screens, venues, cities, movies, users CASCADE
                """);
    }

    private UUID newUser(String email) {
        return userRepository.save(new User("Test", email, "{noop}x", null, UserRole.CUSTOMER)).getId();
    }

    private ResultActions hold(UUID user, Long show, String seatIdsJson) throws Exception {
        return mockMvc.perform(post("/api/shows/" + show + "/holds")
                .with(jwt().jwt(j -> j.subject(user.toString()))
                        .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"showSeatIds\": " + seatIdsJson + "}"));
    }

    private String ids(int... indexes) {
        List<Long> chosen = new ArrayList<>();
        for (int i : indexes) chosen.add(seatIds.get(i));
        return chosen.toString();                       // e.g. "[101, 102]", valid JSON
    }

    private String seatStatus(int index) {
        return jdbc.queryForObject("SELECT status FROM show_seats WHERE id = ?", String.class, seatIds.get(index));
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }

    // ---------- happy path ----------

    @Test
    void holdsSeatsCreatesPendingBookingAndPriceLedger() throws Exception {
        hold(alice, showId, ids(0, 3))                                      // A1 (250) + A4 (600)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.totalAmount").value(850.00))
                .andExpect(jsonPath("$.showSeatIds.length()").value(2))
                .andExpect(jsonPath("$.expiresAt").exists());

        assertThat(seatStatus(0)).isEqualTo("HELD");
        assertThat(seatStatus(3)).isEqualTo("HELD");
        assertThat(seatStatus(1)).isEqualTo("AVAILABLE");
        assertThat(count("booking_seats")).isEqualTo(2);
    }

    // ---------- all-or-nothing ----------

    @Test
    void ifAnySeatIsTakenNothingIsHeld() throws Exception {
        hold(alice, showId, ids(0)).andExpect(status().isCreated());        // Alice takes A1

        hold(bob, showId, ids(0, 1, 2))                                     // Bob wants A1, A2, A3
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("One or more seats were just taken. Please refresh the seat map."));

        assertThat(seatStatus(1)).isEqualTo("AVAILABLE");                  // A2 and A3 were released again
        assertThat(seatStatus(2)).isEqualTo("AVAILABLE");
        assertThat(count("bookings")).isEqualTo(1);                         // Bob's booking rolled back
    }

    @Test
    void seatOfAnotherShowIs409() throws Exception {
        Show other = showRepository.save(new Show(movie, screen, Instant.parse("2030-02-10T12:30:00Z")));
        hold(alice, other.getId(), ids(0))                                  // A1 belongs to the first show
                .andExpect(status().isConflict());
        assertThat(seatStatus(0)).isEqualTo("AVAILABLE");
    }

    // ---------- validation and rules ----------

    @Test
    void invalidRequestsAre400() throws Exception {
        hold(alice, showId, "[]").andExpect(status().isBadRequest());
        hold(alice, showId, "[1,2,3,4,5,6,7,8,9,10,11]").andExpect(status().isBadRequest());
        hold(alice, showId, ids(0, 0))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The same seat was requested more than once"));
    }

    @Test
    void startedShowIs409() throws Exception {
        Show past = showRepository.save(new Show(movie, screen, Instant.parse("2020-01-10T12:30:00Z")));
        hold(alice, past.getId(), ids(0))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("This show has already started"));
    }

    @Test
    void fourthActiveHoldIs409() throws Exception {
        hold(alice, showId, ids(0)).andExpect(status().isCreated());
        hold(alice, showId, ids(1)).andExpect(status().isCreated());
        hold(alice, showId, ids(2)).andExpect(status().isCreated());
        hold(alice, showId, ids(3)).andExpect(status().isConflict());
        hold(bob, showId, ids(3)).andExpect(status().isCreated());          // the cap is per user
    }

    @Test
    void holdNeedsALogin() throws Exception {
        mockMvc.perform(post("/api/shows/" + showId + "/holds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showSeatIds\": " + ids(0) + "}"))
                .andExpect(status().isUnauthorized());
    }

    // ---------- the race ----------

    @Test
    void tenCustomersRaceForOneSeatAndExactlyOneWins() throws Exception {
        int racers = 10;
        List<UUID> users = new ArrayList<>();
        for (int i = 0; i < racers; i++) users.add(newUser("racer" + i + "@example.com"));
        Long target = seatIds.get(0);

        ExecutorService pool = Executors.newFixedThreadPool(racers);
        CountDownLatch startSignal = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (UUID user : users) {
            results.add(pool.submit(() -> {
                startSignal.await();                                         // everyone waits for the gun
                try {
                    holdService.hold(user, showId, new HoldRequest(List.of(target)));
                    return true;
                } catch (ConflictException | PessimisticLockingFailureException lost) {
                    return false;
                }
            }));
        }
        startSignal.countDown();                                             // go!

        int winners = 0;
        for (Future<Boolean> result : results) {
            if (result.get(30, TimeUnit.SECONDS)) winners++;
        }
        pool.shutdown();

        assertThat(winners).isEqualTo(1);
        assertThat(count("bookings")).isEqualTo(1);                          // 9 bookings rolled back
        assertThat(seatStatus(0)).isEqualTo("HELD");
    }
}