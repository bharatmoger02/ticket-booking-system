package com.bharat.ticketbook.ticket;

import com.bharat.ticketbook.IntegrationTest;
import com.bharat.ticketbook.TestData;
import com.bharat.ticketbook.TestData.ShowFixture;
import com.bharat.ticketbook.booking.BookingCancellationService;
import com.bharat.ticketbook.booking.HoldRequest;
import com.bharat.ticketbook.booking.HoldService;
import com.bharat.ticketbook.payment.PaymentMethod;
import com.bharat.ticketbook.payment.PaymentService;
import com.bharat.ticketbook.payment.PaymentWebhookEvent;
import com.bharat.ticketbook.payment.PaymentWebhookService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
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
class CheckInApiTest {

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired TestData testData;
    @Autowired HoldService holdService;
    @Autowired PaymentService paymentService;
    @Autowired PaymentWebhookService webhookService;
    @Autowired BookingCancellationService cancellationService;
    @Autowired CheckInService checkInService;

    private ShowFixture show;
    private UUID alice;

    @BeforeEach
    void setUp() {
        show = testData.showWithSeats(4, "250.00");      // starts 2030-01-10T12:30Z
        alice = testData.customer();
    }

    @AfterEach
    void cleanUp() {
        testData.deleteEverything();
    }

    private UUID confirmedBooking() {
        UUID booking = holdService.hold(alice, show.showId(),
                new HoldRequest(List.of(show.showSeatIds().get(0)))).bookingId();
        String order = paymentService.initiate(alice, booking).gatewayOrderId();
        webhookService.handle(new PaymentWebhookEvent("payment.success", order, "pay_" + UUID.randomUUID(),
                new BigDecimal("250.00"), PaymentMethod.UPI));
        return booking;
    }

    private String codeOf(UUID booking) {
        return jdbc.queryForObject("SELECT unique_code FROM tickets WHERE booking_id = ?", String.class, booking);
    }

    private String ticketStatus(UUID booking) {
        return jdbc.queryForObject("SELECT status FROM tickets WHERE booking_id = ?", String.class, booking);
    }

    private void moveShowToStartIn(String interval) {
        jdbc.update("""
                UPDATE shows SET start_time = now() + ?::interval, end_time = now() + ?::interval + interval '3 hours'
                WHERE id = ?
                """, interval, interval, show.showId());
    }

    private ResultActions scan(String code) throws Exception {
        return mockMvc.perform(post("/api/check-ins")
                .with(jwt().jwt(j -> j.subject(UUID.randomUUID().toString()))
                        .authorities(new SimpleGrantedAuthority("ROLE_STAFF")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"" + code + "\"}"));
    }

    @Test
    void validTicketIsAdmittedOnce() throws Exception {
        UUID booking = confirmedBooking();
        moveShowToStartIn("30 minutes");
        String code = codeOf(booking);

        scan(code).andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingId").value(booking.toString()))
                .andExpect(jsonPath("$.seats[0]").value("A1"))
                .andExpect(jsonPath("$.checkedInAt").isNotEmpty());
        assertThat(ticketStatus(booking)).isEqualTo("USED");

        scan(code).andExpect(status().isConflict())
                .andExpect(jsonPath("$.reason").value("ALREADY_USED"))
                .andExpect(jsonPath("$.checkedInAt").isNotEmpty());
    }

    @Test
    void manyGatesScanningAtOnceAdmitExactlyOnce() throws Exception {
        UUID booking = confirmedBooking();
        moveShowToStartIn("30 minutes");
        String code = codeOf(booking);

        int gates = 8;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(gates);
        List<Future<String>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < gates; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    try {
                        checkInService.checkIn(code);
                        return "ADMITTED";
                    } catch (CheckInRejectedException e) {
                        return e.reason().name();
                    }
                }));
            }
            start.countDown();
            List<String> outcomes = new ArrayList<>();
            for (Future<String> f : futures) {
                outcomes.add(f.get(10, TimeUnit.SECONDS));
            }
            assertThat(Collections.frequency(outcomes, "ADMITTED")).isEqualTo(1);
            assertThat(Collections.frequency(outcomes, "ALREADY_USED")).isEqualTo(gates - 1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void cancelledBookingIsRejected() throws Exception {
        UUID booking = confirmedBooking();
        cancellationService.cancel(alice, booking);       // allowed: the show is still far away
        moveShowToStartIn("30 minutes");

        scan(codeOf(booking)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.reason").value("CANCELLED"));
    }

    @Test
    void tooEarlySaysWhenTheGateOpens() throws Exception {
        UUID booking = confirmedBooking();                 // show is in 2030

        scan(codeOf(booking)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.reason").value("TOO_EARLY"))
                .andExpect(jsonPath("$.opensAt").value("2030-01-10T11:30:00Z"));
        assertThat(ticketStatus(booking)).isEqualTo("ACTIVE");   // nothing consumed
    }

    @Test
    void endedShowIsRejected() throws Exception {
        UUID booking = confirmedBooking();
        moveShowToStartIn("-4 hours");                     // ended an hour ago

        scan(codeOf(booking)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.reason").value("SHOW_ENDED"));
    }

    @Test
    void unknownCodeIs404() throws Exception {
        scan("not-a-real-code").andExpect(status().isNotFound());
    }

    @Test
    void blankCodeIs400() throws Exception {
        scan("   ").andExpect(status().isBadRequest());
    }
}