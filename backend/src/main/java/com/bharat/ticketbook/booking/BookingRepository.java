package com.bharat.ticketbook.booking;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.UUID;

public interface BookingRepository extends JpaRepository<Booking, UUID> {
    long countByUserIdAndStatusAndExpiresAtAfter(UUID userId, BookingStatus status, Instant now);
}