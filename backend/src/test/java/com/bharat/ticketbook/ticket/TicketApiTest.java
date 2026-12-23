package com.bharat.ticketbook.ticket;

import com.bharat.ticketbook.IntegrationTest;
import com.bharat.ticketbook.TestData;
import com.bharat.ticketbook.TestData.ShowFixture;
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
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import static org.hamcrest.Matchers.matchesPattern;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@AutoConfigureMockMvc
class TicketApiTest {

    @Autowired MockMvc mockMvc;
    @Autowired TestData testData;
    @Autowired HoldService holdService;
    @Autowired PaymentService paymentService;
    @Autowired PaymentWebhookService webhookService;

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

    private UUID hold(int index) {
        return holdService.hold(alice, show.showId(),
                new HoldRequest(List.of(show.showSeatIds().get(index)))).bookingId();
    }

    /** Hold, pay, and deliver the success webhook: a CONFIRMED booking with a ticket. */
    private UUID confirmedBooking() {
        UUID booking = hold(0);
        String order = paymentService.initiate(alice, booking).gatewayOrderId();
        webhookService.handle(new PaymentWebhookEvent("payment.success", order, "pay_" + UUID.randomUUID(),
                new BigDecimal("250.00"), PaymentMethod.CARD));
        return booking;
    }

    private ResultActions ticketAs(UUID user, UUID bookingId) throws Exception {
        return mockMvc.perform(get("/api/bookings/" + bookingId + "/ticket")
                .with(jwt().jwt(j -> j.subject(user.toString()))
                        .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))));
    }

    @Test
    void confirmedBookingShowsItsActiveTicket() throws Exception {
        UUID booking = confirmedBooking();

        ticketAs(alice, booking)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.code", matchesPattern("[A-Za-z0-9_-]{32}")))
                .andExpect(jsonPath("$.checkedInAt").isEmpty())
                .andExpect(jsonPath("$.booking.booking.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.booking.seats.length()").value(1));
    }

    @Test
    void pendingBookingHasNoTicket() throws Exception {
        UUID booking = hold(0);
        ticketAs(alice, booking).andExpect(status().isNotFound());
    }

    @Test
    void someoneElsesTicketIsNotFound() throws Exception {
        UUID booking = confirmedBooking();
        ticketAs(bob, booking).andExpect(status().isNotFound());
    }

    @Test
    void requiresLogin() throws Exception {
        UUID booking = confirmedBooking();
        mockMvc.perform(get("/api/bookings/" + booking + "/ticket"))
                .andExpect(status().isUnauthorized());
    }
}