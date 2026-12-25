package com.bharat.ticketbook.catalog;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface SeatRepository extends JpaRepository<Seat, Long> {
    boolean existsByScreenId(Long screenId);

    List<Seat> findByScreenId(Long screenId);

    @Query("""
        select distinct new com.bharat.ticketbook.catalog.ScreenSeatType(s.screen.id, s.seatType)
        from Seat s
        """)
    List<ScreenSeatType> findSeatTypesOfAllScreens();
}