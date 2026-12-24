package com.bharat.ticketbook.booking;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@RestController
@RequestMapping("/api/bookings")
@RequiredArgsConstructor
public class BookingController {

    private final BookingQueryService bookingQueryService;
    private final BookingCancellationService bookingCancellationService;

    @GetMapping
    public List<BookingSummary> myBookings(@AuthenticationPrincipal Jwt jwt,
                                           @RequestParam(defaultValue = "0") @Min(0) @Max(1000) int page) {
        return bookingQueryService.myBookings(userId(jwt), page);
    }

    @GetMapping("/{bookingId}")
    public BookingDetailsResponse myBooking(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID bookingId) {
        return bookingQueryService.myBooking(userId(jwt), bookingId);
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    @PostMapping("/{bookingId}/cancel")
    public BookingDetailsResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID bookingId) {
        bookingCancellationService.cancel(userId(jwt), bookingId);
        return bookingQueryService.myBooking(userId(jwt), bookingId);
    }
}