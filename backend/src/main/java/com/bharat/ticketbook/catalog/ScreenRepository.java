package com.bharat.ticketbook.catalog;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
import java.util.List;

public interface ScreenRepository extends JpaRepository<Screen, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Screen s where s.id = :id")
    Optional<Screen> findByIdForUpdate(@Param("id") Long id);
    @Query("""
        select s from Screen s
        join fetch s.venue v
        join fetch v.city c
        order by c.name, v.name, s.name
        """)
        List<Screen> findAllWithVenueAndCity();
}