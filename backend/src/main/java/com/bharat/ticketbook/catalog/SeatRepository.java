package com.bharat.ticketbook.catalog;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SeatRepository extends JpaRepository<Seat, Long> {
    boolean existsByScreenId(Long screenId);
}