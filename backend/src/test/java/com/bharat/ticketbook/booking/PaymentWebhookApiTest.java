package com.bharat.ticketbook.booking;

import com.bharat.ticketbook.IntegrationTest;
import com.bharat.ticketbook.TestData;
import com.bharat.ticketbook.TestData.ShowFixture;
import com.bharat.ticketbook.payment.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@AutoConfigureMockMvc
class PaymentWebhookApiTest {

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired TestData testData;
    @Autowired HoldService holdService;
    @Autowired HoldExpiryService holdExpiryService;
    @Autowired BookingCancellationService cancellationService;
    @Autowired PaymentService paymentService;
    @Autowired PaymentWebhookService webhookService;
    @Autowired WebhookSignatureVerifier verifier;

    private ShowFixture show;
    private UUID alice;

    @BeforeEach
    void setUp() {
        show = testData.showWithSeats(4, "250.00");
        alice = testData.customer();
    }

    @AfterEach
    void cleanUp() {
        testData.deleteEverything();
    }

    // ---------- helpers ----------

    private UUID hold(int... indexes) {
        List<Long> ids = new java.util.ArrayList<>();
        for (int i : indexes) ids.add(show.showSeatIds().get(i));
        return holdService.hold(alice, show.showId(), new HoldRequest(ids)).bookingId();
    }

    private String startPayment(UUID booking) {
        return paymentService.initiate(alice, booking).gatewayOrderId();
    }

    private static String event(String type, String orderId, String amount) {
        return """
                {"event":"%s","orderId":"%s","paymentId":"pay_%s","amount":%s,"method":"UPI"}
                """.formatted(type, orderId, UUID.randomUUID().toString().replace("-", ""), amount);
    }

    private ResultActions deliver(String json) throws Exception {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        return mockMvc.perform(post("/api/webhooks/payment")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-Gateway-Signature", verifier.sign(body))
                .content(body));
    }

    private String paymentStatus(String orderId) {
        return jdbc.queryForObject("SELECT status FROM payments WHERE gateway_order_id = ?", String.class, orderId);
    }

    private int ticketCount(UUID booking) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM tickets WHERE booking_id = ?", Integer.class, booking);
    }

    // ---------- signature ----------

    @Test
    void wrongOrMissingSignatureIs401AndChangesNothing() throws Exception {
        UUID booking = hold(0);
        String order = startPayment(booking);
        String json = event("payment.success", order, "250.00");

        mockMvc.perform(post("/api/webhooks/payment").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/webhooks/payment").contentType(MediaType.APPLICATION_JSON)
                        .header("X-Gateway-Signature", "00".repeat(32)).content(json))
                .andExpect(status().isUnauthorized());

        assertThat(paymentStatus(order)).isEqualTo("INITIATED");
        assertThat(testData.bookingStatus(booking)).isEqualTo("PENDING");
    }

    // ---------- success ----------

    @Test
    void successConfirmsBookingBooksSeatsAndIssuesOneTicket() throws Exception {
        UUID booking = hold(0, 1);
        String order = startPayment(booking);

        deliver(event("payment.success", order, "500.00")).andExpect(status().isOk());

        assertThat(testData.bookingStatus(booking)).isEqualTo("CONFIRMED");
        assertThat(testData.seatStatus(show.showSeatIds().get(0))).isEqualTo("BOOKED");
        assertThat(testData.seatStatus(show.showSeatIds().get(1))).isEqualTo("BOOKED");
        assertThat(paymentStatus(order)).isEqualTo("SUCCESS");
        assertThat(ticketCount(booking)).isEqualTo(1);
    }

    @Test
    void duplicateDeliveryIsIgnored() throws Exception {
        UUID booking = hold(0);
        String json = event("payment.success", startPayment(booking), "250.00");

        deliver(json).andExpect(status().isOk());
        deliver(json).andExpect(status().isOk());          // the very same event again

        assertThat(ticketCount(booking)).isEqualTo(1);
    }

    @Test
    void parallelDuplicatesConfirmExactlyOnce() throws Exception {
        UUID booking = hold(0);
        String order = startPayment(booking);
        PaymentWebhookEvent e = new PaymentWebhookEvent("payment.success", order, "pay_dup",
                new BigDecimal("250.00"), PaymentMethod.UPI);

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> a = pool.submit(() -> { start.await(); webhookService.handle(e); return null; });
            Future<?> b = pool.submit(() -> { start.await(); webhookService.handle(e); return null; });
            start.countDown();
            a.get(10, TimeUnit.SECONDS);
            b.get(10, TimeUnit.SECONDS);                     // neither fails: the second waits, then sees SUCCESS
        } finally {
            pool.shutdownNow();
        }

        assertThat(paymentStatus(order)).isEqualTo("SUCCESS");
        assertThat(ticketCount(booking)).isEqualTo(1);
    }

    @Test
    void successAfterCancelGoesToRefund() throws Exception {
        UUID booking = hold(0);
        String order = startPayment(booking);
        cancellationService.cancel(alice, booking);

        deliver(event("payment.success", order, "250.00")).andExpect(status().isOk());

        assertThat(testData.bookingStatus(booking)).isEqualTo("CANCELLED");
        assertThat(paymentStatus(order)).isEqualTo("REFUND_PENDING");
        assertThat(ticketCount(booking)).isZero();
    }

    @Test
    void amountMismatchIsFlaggedAndBookingStaysPending() throws Exception {
        UUID booking = hold(0);
        String order = startPayment(booking);

        deliver(event("payment.success", order, "1.00")).andExpect(status().isOk());

        assertThat(paymentStatus(order)).isEqualTo("REFUND_PENDING");
        assertThat(jdbc.queryForObject("SELECT review_reason FROM payments WHERE gateway_order_id = ?",
                String.class, order)).isEqualTo("AMOUNT_MISMATCH");
        assertThat(testData.bookingStatus(booking)).isEqualTo("PENDING");
        assertThat(testData.seatStatus(show.showSeatIds().get(0))).isEqualTo("HELD");
    }

    // ---------- failure / late success ----------

    @Test
    void lateSuccessAfterFailureStillConfirms() throws Exception {
        UUID booking = hold(0);
        String order = startPayment(booking);

        deliver(event("payment.failed", order, "250.00")).andExpect(status().isOk());
        assertThat(paymentStatus(order)).isEqualTo("FAILED");

        deliver(event("payment.success", order, "250.00")).andExpect(status().isOk());
        assertThat(paymentStatus(order)).isEqualTo("SUCCESS");
        assertThat(testData.bookingStatus(booking)).isEqualTo("CONFIRMED");
    }

    @Test
    void failureArrivingAfterSuccessIsIgnored() throws Exception {
        UUID booking = hold(0);
        String order = startPayment(booking);

        deliver(event("payment.success", order, "250.00")).andExpect(status().isOk());
        deliver(event("payment.failed", order, "250.00")).andExpect(status().isOk());

        assertThat(paymentStatus(order)).isEqualTo("SUCCESS");
    }

    // ---------- refund / unknown ----------

    @Test
    void refundEventCompletesAPendingRefund() throws Exception {
        UUID booking = hold(0);
        String order = startPayment(booking);
        cancellationService.cancel(alice, booking);
        deliver(event("payment.success", order, "250.00"));             // → REFUND_PENDING

        deliver(event("refund.processed", order, "250.00")).andExpect(status().isOk());
        deliver(event("refund.processed", order, "250.00")).andExpect(status().isOk());   // duplicate

        assertThat(paymentStatus(order)).isEqualTo("REFUNDED");
    }

    @Test
    void unknownOrderIsAcknowledged() throws Exception {
        deliver(event("payment.success", "order_nobody", "250.00")).andExpect(status().isOk());
    }

    // ---------- the real race (§3.4 "Race with the expiry job") ----------

    @Test
    void successRacingTheExpiryJobHasExactlyOneWinner() throws Exception {
        UUID booking = hold(0);
        String order = startPayment(booking);
        testData.backdate(booking);                                       // expired, job not run yet
        PaymentWebhookEvent e = new PaymentWebhookEvent("payment.success", order, "pay_race",
                new BigDecimal("250.00"), PaymentMethod.UPI);

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> job = pool.submit(() -> { start.await(); return holdExpiryService.expireBatch(200); });
            Future<?> hook = pool.submit(() -> { start.await(); webhookService.handle(e); return null; });
            start.countDown();
            job.get(10, TimeUnit.SECONDS);
            hook.get(10, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        String bookingStatus = testData.bookingStatus(booking);
        String payment = paymentStatus(order);
        if (bookingStatus.equals("CONFIRMED")) {
            assertThat(payment).isEqualTo("SUCCESS");
            assertThat(ticketCount(booking)).isEqualTo(1);
            assertThat(testData.seatStatus(show.showSeatIds().get(0))).isEqualTo("BOOKED");
        } else {
            assertThat(bookingStatus).isEqualTo("EXPIRED");
            assertThat(payment).isEqualTo("REFUND_PENDING");
            assertThat(ticketCount(booking)).isZero();
            assertThat(testData.seatStatus(show.showSeatIds().get(0))).isEqualTo("AVAILABLE");
        }
    }
}