package com.bharat.ticketbook.show;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ShowSeatRepository extends JpaRepository<ShowSeat, Long> {
    @Query("""
        select new com.bharat.ticketbook.show.SeatMapEntry(
            ss.id, s.rowLabel, s.seatNumber, s.seatType, ss.price, ss.status)
        from ShowSeat ss
        join ss.seat s
        where ss.show.id = :showId
        order by length(s.rowLabel), s.rowLabel, s.seatNumber
        """)
    List<SeatMapEntry> findSeatMap(@Param("showId") Long showId);
}