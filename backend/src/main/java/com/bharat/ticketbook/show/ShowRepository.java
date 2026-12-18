package com.bharat.ticketbook.show;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ShowRepository extends JpaRepository<Show, Long> {
    @Query("""
        select sh from Show sh
        join fetch sh.movie
        join fetch sh.screen sc
        join fetch sc.venue v
        join fetch v.city
        where sh.id = :id
        """)
    Optional<Show> findDetailsById(@Param("id") Long id);
}