package com.bharat.ticketbook.booking;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface BookingSeatRepository extends JpaRepository<BookingSeat, Long> {
    @Query("""
        select new com.bharat.ticketbook.booking.BookedSeat(s.rowLabel, s.seatNumber, s.seatType, bs.pricePaid)
        from BookingSeat bs
        join bs.seat s
        where bs.booking.id = :bookingId
        order by length(s.rowLabel), s.rowLabel, s.seatNumber
        """)
    List<BookedSeat> findSeatsOfBooking(@Param("bookingId") UUID bookingId);
}