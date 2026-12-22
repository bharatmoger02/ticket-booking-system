package com.bharat.ticketbook.ticket;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class TicketController {

    private final TicketQueryService ticketQueryService;

    @GetMapping("/api/bookings/{bookingId}/ticket")
    public TicketResponse myTicket(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID bookingId) {
        return ticketQueryService.myTicket(UUID.fromString(jwt.getSubject()), bookingId);
    }
}