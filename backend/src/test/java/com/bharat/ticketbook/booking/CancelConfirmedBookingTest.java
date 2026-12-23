package com.bharat.ticketbook.booking;

import com.bharat.ticketbook.IntegrationTest;
import com.bharat.ticketbook.TestData;
import com.bharat.ticketbook.TestData.ShowFixture;
import com.bharat.ticketbook.common.error.ConflictException;
import com.bharat.ticketbook.payment.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@AutoConfigureMockMvc
class CancelConfirmedBookingTest {

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired TestData testData;
    @Autowired HoldService holdService;
    @Autowired PaymentService paymentService;
    @Autowired PaymentWebhookService webhookService;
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

    // ---------- helpers ----------

    private Long seat(int index) {
        return show.showSeatIds().get(index);
    }

    private UUID hold(UUID user, int index) {
        return holdService.hold(user, show.showId(), new HoldRequest(List.of(seat(index)))).bookingId();
    }

    private void succeed(String orderId) {
        webhookService.handle(new PaymentWebhookEvent("payment.success", orderId, "pay_" + UUID.randomUUID(),
                new BigDecimal("250.00"), PaymentMethod.UPI));
    }

    private UUID confirmedBooking() {
        UUID booking = hold(alice, 0);
        succeed(paymentService.initiate(alice, booking).gatewayOrderId());
        return booking;
    }

    private ResultActions cancelAs(UUID user, UUID bookingId) throws Exception {
        return mockMvc.perform(post("/api/bookings/" + bookingId + "/cancel")
                .with(jwt().jwt(j -> j.subject(user.toString()))
                        .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))));
    }

    private String ticketStatus(UUID booking) {
        return jdbc.queryForObject("SELECT status FROM tickets WHERE booking_id = ?", String.class, booking);
    }

    private List<String> paymentStatuses(UUID booking) {
        return jdbc.queryForList("SELECT status FROM payments WHERE booking_id = ? ORDER BY created_at",
                String.class, booking);
    }

    private void moveShowToStartIn(String interval) {
        jdbc.update("""
                UPDATE shows SET start_time = now() + ?::interval, end_time = now() + ?::interval + interval '3 hours'
                WHERE id = ?
                """, interval, interval, show.showId());
    }

    // ---------- tests ----------

    @Test
    void cancellingAConfirmedBookingReleasesSeatsVoidsTicketAndQueuesRefund() throws Exception {
        UUID booking = confirmedBooking();

        cancelAs(alice, booking)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.status").value("CANCELLED"))
                .andExpect(jsonPath("$.seats.length()").value(1));          // ledger kept

        assertThat(testData.seatStatus(seat(0))).isEqualTo("AVAILABLE");
        assertThat(ticketStatus(booking)).isEqualTo("VOID");
        assertThat(paymentStatuses(booking)).containsExactly("REFUND_PENDING");
    }

    @Test
    void releasedSeatCanBeSoldAgain() throws Exception {
        UUID booking = confirmedBooking();
        cancelAs(alice, booking).andExpect(status().isOk());

        UUID bobs = hold(bob, 0);                                           // same seat
        assertThat(testData.bookingStatus(bobs)).isEqualTo("PENDING");
    }

    @Test
    void voidTicketIsStillShown() throws Exception {
        UUID booking = confirmedBooking();
        cancelAs(alice, booking).andExpect(status().isOk());

        mockMvc.perform(get("/api/bookings/" + booking + "/ticket")
                        .with(jwt().jwt(j -> j.subject(alice.toString()))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VOID"));
    }

    @Test
    void pastTheCutoffIs409AndNothingChanges() throws Exception {
        UUID booking = confirmedBooking();
        moveShowToStartIn("1 hour");                                        // inside the 2 h cutoff

        cancelAs(alice, booking)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cancellation closes 2 hours before the show starts"));

        assertThat(testData.bookingStatus(booking)).isEqualTo("CONFIRMED");
        assertThat(testData.seatStatus(seat(0))).isEqualTo("BOOKED");
        assertThat(ticketStatus(booking)).isEqualTo("ACTIVE");
        assertThat(paymentStatuses(booking)).containsExactly("SUCCESS");
    }

    @Test
    void usedTicketRollsBackTheWholeCancellation() throws Exception {
        UUID booking = confirmedBooking();
        jdbc.update("UPDATE tickets SET status = 'USED', checked_in_at = now() WHERE booking_id = ?", booking);

        cancelAs(alice, booking).andExpect(status().isConflict());

        assertThat(testData.bookingStatus(booking)).isEqualTo("CONFIRMED");     // step 2 rolled back
        assertThat(testData.seatStatus(seat(0))).isEqualTo("BOOKED");           // step 3 rolled back
        assertThat(paymentStatuses(booking)).containsExactly("SUCCESS");
    }

    @Test
    void secondCancelIs409() throws Exception {
        UUID booking = confirmedBooking();
        cancelAs(alice, booking).andExpect(status().isOk());
        cancelAs(alice, booking)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("This booking is already cancelled"));
    }

    @Test
    void someoneElsesConfirmedBookingIsNotFound() throws Exception {
        UUID booking = confirmedBooking();
        cancelAs(bob, booking).andExpect(status().isNotFound());
        assertThat(testData.bookingStatus(booking)).isEqualTo("CONFIRMED");
    }

    // ---------- races ----------

    @Test
    void parallelCancelsHaveExactlyOneWinner() throws Exception {
        UUID booking = confirmedBooking();

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Future<Boolean>> results = new ArrayList<>();
        try {
            for (int i = 0; i < 2; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    try {
                        cancellationService.cancel(alice, booking);
                        return true;
                    } catch (ConflictException e) {
                        return false;
                    }
                }));
            }
            start.countDown();
            int winners = 0;
            for (Future<Boolean> r : results) if (r.get(10, TimeUnit.SECONDS)) winners++;
            assertThat(winners).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }

        assertThat(paymentStatuses(booking)).containsExactly("REFUND_PENDING");
        assertThat(ticketStatus(booking)).isEqualTo("VOID");
    }

    @Test
    void cancelRacingALateSecondPaymentRefundsBoth() throws Exception {
        UUID booking = hold(alice, 0);
        String first = paymentService.initiate(alice, booking).gatewayOrderId();
        String second = paymentService.initiate(alice, booking).gatewayOrderId();   // user retried checkout
        succeed(first);                                                               // CONFIRMED by the first

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> cancel = pool.submit(() -> { start.await(); cancellationService.cancel(alice, booking); return null; });
            Future<?> late = pool.submit(() -> { start.await(); succeed(second); return null; });
            start.countDown();
            cancel.get(10, TimeUnit.SECONDS);        // no deadlock: both lock a payment first, then the booking
            late.get(10, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        // Whatever the order, both payments end up refunded and the booking is cancelled
        assertThat(testData.bookingStatus(booking)).isEqualTo("CANCELLED");
        assertThat(paymentStatuses(booking)).containsExactly("REFUND_PENDING", "REFUND_PENDING");
    }
}
