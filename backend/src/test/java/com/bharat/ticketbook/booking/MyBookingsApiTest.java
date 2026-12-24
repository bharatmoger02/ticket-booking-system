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
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@AutoConfigureMockMvc
@Transactional
class MyBookingsApiTest {

    @Autowired MockMvc mockMvc;
    @Autowired EntityManager em;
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
    private final List<Long> seatIds = new ArrayList<>();   // A1–A3 SILVER 250, B1 RECLINER 600
    private UUID alice;
    private UUID bob;

    @BeforeEach
    void setUp() {
        City city = cityRepository.save(new City("Pune", "Maharashtra"));
        Venue venue = venueRepository.save(new Venue("PVR Phoenix", "Viman Nagar", city));
        Screen screen = screenRepository.save(new Screen("Audi 1", venue));
        Movie movie = movieRepository.save(new Movie("Test Movie", 150, "Hindi", "Drama", "UA",
                null, LocalDate.of(2029, 1, 1)));
        Show show = showRepository.save(new Show(movie, screen, Instant.parse("2030-01-10T12:30:00Z")));
        showId = show.getId();

        // Saved B first, so sorting is really tested
        seatIds.add(addSeat(show, screen, "B", 1, SeatType.RECLINER, "600.00"));
        for (int n = 1; n <= 3; n++) seatIds.add(addSeat(show, screen, "A", n, SeatType.SILVER, "250.00"));

        alice = userRepository.save(new User("Alice", "alice@example.com", "{noop}x", null, UserRole.CUSTOMER)).getId();
        bob = userRepository.save(new User("Bob", "bob@example.com", "{noop}x", null, UserRole.CUSTOMER)).getId();
    }

    private Long addSeat(Show show, Screen screen, String row, int number, SeatType type, String price) {
        Seat seat = seatRepository.save(new Seat(screen, row, number, type));
        return showSeatRepository.save(new ShowSeat(show, seat, new BigDecimal(price))).getId();
    }

    /** seatIds indexes: 0 = B1, 1 = A1, 2 = A2, 3 = A3 */
    private UUID hold(UUID user, int... indexes) {
        List<Long> ids = new ArrayList<>();
        for (int i : indexes) ids.add(seatIds.get(i));
        return holdService.hold(user, showId, new HoldRequest(ids)).bookingId();
    }

    private ResultActions getAs(UUID user, String url) throws Exception {
        return mockMvc.perform(get(url)
                .with(jwt().jwt(j -> j.subject(user.toString()))
                        .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))));
    }

    @Test
    void listShowsOnlyMyOwnBookings() throws Exception {
        hold(alice, 1);
        hold(alice, 2);
        hold(bob, 3);

        getAs(alice, "/api/bookings")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].movieTitle").value("Test Movie"))
                .andExpect(jsonPath("$[0].venueName").value("PVR Phoenix"))
                .andExpect(jsonPath("$[0].status").value("PENDING"));

        getAs(bob, "/api/bookings").andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void listIsOneQuery() throws Exception {
        hold(alice, 1);
        hold(alice, 2);
        em.flush();
        em.clear();
        Statistics stats = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        stats.clear();

        getAs(alice, "/api/bookings").andExpect(status().isOk());

        assertThat(stats.getPrepareStatementCount()).isEqualTo(1);
    }

    @Test
    void detailsListSeatsInCinemaOrderWithPrices() throws Exception {
        UUID booking = hold(alice, 0, 2, 1);                               // B1, A2, A1

        getAs(alice, "/api/bookings/" + booking)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.bookingId").value(booking.toString()))
                .andExpect(jsonPath("$.booking.totalAmount").value(1100.00))
                .andExpect(jsonPath("$.seats.length()").value(3))
                .andExpect(jsonPath("$.seats[0].rowLabel").value("A"))
                .andExpect(jsonPath("$.seats[0].seatNumber").value(1))
                .andExpect(jsonPath("$.seats[2].rowLabel").value("B"))
                .andExpect(jsonPath("$.seats[2].pricePaid").value(600.00));
    }

    @Test
    void someoneElsesBookingIs404NotForbidden() throws Exception {
        UUID alicesBooking = hold(alice, 1);

        getAs(bob, "/api/bookings/" + alicesBooking)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Booking not found"));
    }

    @Test
    void unknownOrMalformedIdIsRejected() throws Exception {
        getAs(alice, "/api/bookings/" + UUID.randomUUID()).andExpect(status().isNotFound());
        getAs(alice, "/api/bookings/not-a-uuid").andExpect(status().isBadRequest());
    }

    @Test
    void bookingsNeedALogin() throws Exception {
        mockMvc.perform(get("/api/bookings")).andExpect(status().isUnauthorized());
    }

    @Test
    void olderBookingsAreOnTheNextPage() throws Exception {
        for (int i = 0; i < 21; i++) {
            em.persist(new Booking(em.getReference(User.class, alice),
                    em.getReference(Show.class, showId), Duration.ofMinutes(10)));
        }

        getAs(alice, "/api/bookings").andExpect(jsonPath("$.length()").value(20));
        getAs(alice, "/api/bookings?page=1").andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void negativePageIs400() throws Exception {
        getAs(alice, "/api/bookings?page=-1").andExpect(status().isBadRequest());
    }
}