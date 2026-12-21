package com.bharat.ticketbook.booking;

import com.bharat.ticketbook.IntegrationTest;
import com.bharat.ticketbook.TestData;
import com.bharat.ticketbook.TestData.ShowFixture;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@AutoConfigureMockMvc
class PaymentInitiationApiTest {

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired TestData testData;
    @Autowired HoldService holdService;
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

    private UUID hold(UUID user, int... indexes) {
        List<Long> ids = new java.util.ArrayList<>();
        for (int i : indexes) ids.add(show.showSeatIds().get(i));
        return holdService.hold(user, show.showId(), new HoldRequest(ids)).bookingId();
    }

    private ResultActions payAs(UUID user, UUID bookingId) throws Exception {
        return mockMvc.perform(post("/api/bookings/" + bookingId + "/payments")
                .with(jwt().jwt(j -> j.subject(user.toString()))
                        .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))));
    }

    private List<String> paymentStatuses(UUID bookingId) {
        return jdbc.queryForList("SELECT status FROM payments WHERE booking_id = ?", String.class, bookingId);
    }

    @Test
    void createsAnInitiatedPaymentForTheBookingTotal() throws Exception {
        UUID booking = hold(alice, 0, 1);

        payAs(alice, booking)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(500.00))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.gatewayOrderId", startsWith("order_")));

        assertThat(paymentStatuses(booking)).containsExactly("INITIATED");
    }

    @Test
    void retryCreatesASecondOrder() throws Exception {
        UUID booking = hold(alice, 0);
        payAs(alice, booking).andExpect(status().isCreated());
        payAs(alice, booking).andExpect(status().isCreated());

        assertThat(paymentStatuses(booking)).containsExactly("INITIATED", "INITIATED");
        Integer distinctOrders = jdbc.queryForObject(
                "SELECT COUNT(DISTINCT gateway_order_id) FROM payments WHERE booking_id = ?", Integer.class, booking);
        assertThat(distinctOrders).isEqualTo(2);
    }

    @Test
    void someoneElsesBookingIsNotFound() throws Exception {
        UUID booking = hold(alice, 0);
        payAs(bob, booking).andExpect(status().isNotFound());
        assertThat(paymentStatuses(booking)).isEmpty();
    }

    @Test
    void cancelledBookingCannotBePaid() throws Exception {
        UUID booking = hold(alice, 0);
        cancellationService.cancel(alice, booking);
        payAs(alice, booking).andExpect(status().isConflict());
        assertThat(paymentStatuses(booking)).isEmpty();
    }

    @Test
    void expiredHoldCannotBePaidEvenBeforeTheJobRuns() throws Exception {
        UUID booking = hold(alice, 0);
        testData.backdate(booking);                       // still PENDING, but expires_at is in the past
        payAs(alice, booking).andExpect(status().isConflict());
        assertThat(paymentStatuses(booking)).isEmpty();
    }

    @Test
    void requiresLogin() throws Exception {
        UUID booking = hold(alice, 0);
        mockMvc.perform(post("/api/bookings/" + booking + "/payments"))
                .andExpect(status().isUnauthorized());
    }
}