package com.bharat.ticketbook.show;
import com.bharat.ticketbook.catalog.Movie;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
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

    @Query("""
        select sh from Show sh
        join fetch sh.screen sc
        join fetch sc.venue v
        where sh.movie.id = :movieId
          and v.city.id = :cityId
          and sh.startTime >= :from and sh.startTime < :to
        order by v.name, sh.startTime
        """)
    List<Show> findForMovieInCity(@Param("movieId") Long movieId, @Param("cityId") Long cityId,
                                  @Param("from") Instant from, @Param("to") Instant to);

    @Query("""
        select distinct m from Show sh
        join sh.movie m
        join sh.screen sc
        join sc.venue v
        where v.city.id = :cityId and sh.startTime > :now
        order by m.title
        """)
    List<Movie> findMoviesWithUpcomingShows(@Param("cityId") Long cityId, @Param("now") Instant now);
}