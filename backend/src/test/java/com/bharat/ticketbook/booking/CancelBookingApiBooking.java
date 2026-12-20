package com.bharat.ticketbook.booking;

import com.bharat.ticketbook.IntegrationTest;
import com.bharat.ticketbook.TestData;
import com.bharat.ticketbook.TestData.ShowFixture;
import com.bharat.ticketbook.common.error.ConflictException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@AutoConfigureMockMvc
class CancelBookingApiTest {

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired TestData testData;
    @Autowired HoldService holdService;
    @Autowired HoldExpiryService holdExpiryService;
    @Autowired BookingCancellationService cancellationService;

    private ShowFixture show;
    private UUID alice;
    private UUID bob;

    @BeforeEach
    void setUp() {
        show = testData.showWithSeats(4, "250.00");
        alice = testData.customer();
        bob = testData.customer();
    }

    @AfterEach
    void cleanUp() {
        testData.deleteEverything();
    }

    private Long seat(int index) {
        return show.showSeatIds().get(index);
    }

    private UUID hold(UUID user, int... indexes) {
        List<Long> ids = new java.util.ArrayList<>();
        for (int i : indexes) ids.add(seat(i));
        return holdService.hold(user, show.showId(), new HoldRequest(ids)).bookingId();
    }

    private ResultActions cancelAs(UUID user, UUID bookingId) throws Exception {
        return mockMvc.perform(post("/api/bookings/" + bookingId + "/cancel")
                .with(jwt().jwt(j -> j.subject(user.toString()))
                        .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))));
    }

    @Test
    void cancellingReleasesSeatsAndKeepsTheLedger() throws Exception {
        UUID booking = hold(alice, 0, 1);

        cancelAs(alice, booking)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.status").value("CANCELLED"))
                .andExpect(jsonPath("$.seats.length()").value(2));                 // ledger still there

        assertThat(testData.seatStatus(seat(0))).isEqualTo("AVAILABLE");
        assertThat(testData.seatStatus(seat(1))).isEqualTo("AVAILABLE");
    }

    @Test
    void releasedSeatsCanBeHeldByOthersImmediately() throws Exception {
        UUID booking = hold(alice, 0);
        cancelAs(alice, booking).andExpect(status().isOk());

        UUID bobsBooking = hold(bob, 0);                                           // no 10-minute wait
        assertThat(testData.bookingStatus(bobsBooking)).isEqualTo("PENDING");
    }

    @Test
    void cancellingTwiceIs409() throws Exception {
        UUID booking = hold(alice, 0);
        cancelAs(alice, booking).andExpect(status().isOk());

        cancelAs(alice, booking)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("This booking is already cancelled"));
    }

    @Test
    void expiredBookingIs409() throws Exception {
        UUID booking = hold(alice, 0);
        testData.backdate(booking);
        holdExpiryService.expireBatch(200);

        cancelAs(alice, booking)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("This booking has already expired"));
    }

    @Test
    void someoneElsesBookingIs404AndStaysHeld() throws Exception {
        UUID alicesBooking = hold(alice, 0);

        cancelAs(bob, alicesBooking).andExpect(status().isNotFound());

        assertThat(testData.bookingStatus(alicesBooking)).isEqualTo("PENDING");
        assertThat(testData.seatStatus(seat(0))).isEqualTo("HELD");
    }

    @Test
    void cancelRacingTheExpiryJobHasExactlyOneWinner() throws Exception {
        UUID booking = hold(alice, 0, 1);
        testData.backdate(booking);                                                // job and user both want it

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch startSignal = new CountDownLatch(1);
        Future<Boolean> userWon = pool.submit(() -> {
            startSignal.await();
            try {
                cancellationService.cancel(alice, booking);
                return true;
            } catch (ConflictException lost) {
                return false;
            }
        });
        Future<Integer> jobExpired = pool.submit(() -> {
            startSignal.await();
            return holdExpiryService.expireBatch(200);
        });
        startSignal.countDown();

        boolean cancelled = userWon.get(30, TimeUnit.SECONDS);
        int expired = jobExpired.get(30, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(cancelled ? 1 : 0).as("exactly one of them changed the booking")
                .isEqualTo(1 - expired);
        assertThat(testData.bookingStatus(booking)).isEqualTo(cancelled ? "CANCELLED" : "EXPIRED");
        assertThat(testData.seatStatus(seat(0))).isEqualTo("AVAILABLE");
        assertThat(testData.seatStatus(seat(1))).isEqualTo("AVAILABLE");
    }
}