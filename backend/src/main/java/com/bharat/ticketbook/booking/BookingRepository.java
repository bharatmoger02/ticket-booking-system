package com.bharat.ticketbook.booking;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;


import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingRepository extends JpaRepository<Booking, UUID> {
    long countByUserIdAndStatusAndExpiresAtAfter(UUID userId, BookingStatus status, Instant now);

    @Query("""
        select new com.bharat.ticketbook.booking.BookingSummary(
            b.id, b.status, b.totalAmount, b.createdAt, b.expiresAt,
            sh.id, sh.startTime, m.title, v.name)
        from Booking b
        join b.show sh
        join sh.movie m
        join sh.screen sc
        join sc.venue v
        where b.user.id = :userId
        order by b.createdAt desc, b.id desc
        """)
    List<BookingSummary> findSummariesOfUser(@Param("userId") UUID userId, Pageable pageable);

    @Query("""
        select new com.bharat.ticketbook.booking.BookingSummary(
            b.id, b.status, b.totalAmount, b.createdAt, b.expiresAt,
            sh.id, sh.startTime, m.title, v.name)
        from Booking b
        join b.show sh
        join sh.movie m
        join sh.screen sc
        join sc.venue v
        where b.id = :bookingId and b.user.id = :userId
        """)
    Optional<BookingSummary> findSummaryOfUser(@Param("bookingId") UUID bookingId, @Param("userId") UUID userId);

    Optional<Booking> findByIdAndUserId(UUID id, UUID userId);
}