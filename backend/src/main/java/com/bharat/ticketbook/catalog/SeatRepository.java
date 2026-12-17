package com.bharat.ticketbook.catalog;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SeatRepository extends JpaRepository<Seat, Long> {
    boolean existsByScreenId(Long screenId);

    List<Seat> findByScreenId(Long screenId);
}