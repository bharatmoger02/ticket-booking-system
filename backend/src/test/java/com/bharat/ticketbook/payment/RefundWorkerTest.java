package com.bharat.ticketbook.payment;

import com.bharat.ticketbook.IntegrationTest;
import com.bharat.ticketbook.TestData;
import com.bharat.ticketbook.TestData.ShowFixture;
import com.bharat.ticketbook.booking.BookingCancellationService;
import com.bharat.ticketbook.booking.HoldRequest;
import com.bharat.ticketbook.booking.HoldService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class RefundWorkerTest {

    @Autowired JdbcTemplate jdbc;
    @Autowired TestData testData;
    @Autowired HoldService holdService;
    @Autowired PaymentService paymentService;
    @Autowired PaymentWebhookService webhookService;
    @Autowired BookingCancellationService cancellationService;
    @Autowired RefundWorker refundWorker;
    @Autowired FakePaymentGateway gateway;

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

    /** A paid booking that was cancelled: its payment is REFUND_PENDING. Returns the order id. */
    private String refundPendingPayment(int seatIndex) {
        UUID booking = holdService.hold(alice, show.showId(),
                new HoldRequest(List.of(show.showSeatIds().get(seatIndex)))).bookingId();
        String order = paymentService.initiate(alice, booking).gatewayOrderId();
        webhookService.handle(new PaymentWebhookEvent("payment.success", order, "pay_" + UUID.randomUUID(),
                new BigDecimal("250.00"), PaymentMethod.UPI));
        cancellationService.cancel(alice, booking);
        return order;
    }

    private String gatewayPaymentId(String order) {
        return jdbc.queryForObject("SELECT gateway_payment_id FROM payments WHERE gateway_order_id = ?",
                String.class, order);
    }

    private String status(String order) {
        return jdbc.queryForObject("SELECT status FROM payments WHERE gateway_order_id = ?", String.class, order);
    }

    private void expireLease(String order) {
        jdbc.update("UPDATE payments SET refund_requested_at = now() - interval '1 hour' WHERE gateway_order_id = ?",
                order);
    }

    @Test
    void requestsTheRefundAndWaitsForTheWebhook() {
        String order = refundPendingPayment(0);

        assertThat(refundWorker.runOnce()).isEqualTo(1);

        assertThat(gateway.refundsMadeFor(gatewayPaymentId(order))).isEqualTo(1);
        assertThat(status(order)).isEqualTo("REFUND_PENDING");               // REFUNDED only via the webhook
        assertThat(jdbc.queryForObject("SELECT refund_requested_at IS NOT NULL FROM payments WHERE gateway_order_id = ?",
                Boolean.class, order)).isTrue();
    }

    @Test
    void doesNotAskAgainWhileTheLeaseIsFresh() {
        refundPendingPayment(0);
        assertThat(refundWorker.runOnce()).isEqualTo(1);
        assertThat(refundWorker.runOnce()).isZero();                          // waiting for the webhook
    }

    @Test
    void retryAfterTheLeaseExpiresNeverRefundsTwice() {
        String order = refundPendingPayment(0);
        refundWorker.runOnce();
        expireLease(order);                                                  // as if we crashed after the call

        assertThat(refundWorker.runOnce()).isEqualTo(1);                     // asked again…
        assertThat(gateway.refundsMadeFor(gatewayPaymentId(order))).isEqualTo(1);   // …same key, one refund
    }

    @Test
    void refundWebhookFinishesItAndTheWorkerStops() {
        String order = refundPendingPayment(0);
        refundWorker.runOnce();
        webhookService.handle(new PaymentWebhookEvent("refund.processed", order, null, null, null));

        assertThat(status(order)).isEqualTo("REFUNDED");
        expireLease(order);
        assertThat(refundWorker.runOnce()).isZero();
    }

    @Test
    void leavesOtherPaymentsAlone() {
        UUID booking = holdService.hold(alice, show.showId(),
                new HoldRequest(List.of(show.showSeatIds().get(0)))).bookingId();
        String initiated = paymentService.initiate(alice, booking).gatewayOrderId();

        assertThat(refundWorker.runOnce()).isZero();
        assertThat(status(initiated)).isEqualTo("INITIATED");
    }

    @Test
    void twoWorkersInParallelClaimEachPaymentOnce() throws Exception {
        List<String> orders = List.of(refundPendingPayment(0), refundPendingPayment(1), refundPendingPayment(2));

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> a = pool.submit(() -> { start.await(); return refundWorker.runOnce(); });
            Future<Integer> b = pool.submit(() -> { start.await(); return refundWorker.runOnce(); });
            start.countDown();
            assertThat(a.get(10, TimeUnit.SECONDS) + b.get(10, TimeUnit.SECONDS)).isEqualTo(3);
        } finally {
            pool.shutdownNow();
        }

        for (String order : orders) {
            assertThat(gateway.refundsMadeFor(gatewayPaymentId(order))).isEqualTo(1);
        }
    }
}