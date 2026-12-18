package com.bharat.ticketbook.show;

import com.bharat.ticketbook.catalog.*;
import com.bharat.ticketbook.common.error.NotFoundException;
import com.bharat.ticketbook.config.CatalogProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Read-only queries for customers browsing shows. */
@Service
@RequiredArgsConstructor
public class ShowQueryService {

    private final ShowRepository showRepository;
    private final ShowSeatRepository showSeatRepository;
    private final MovieRepository movieRepository;
    private final CityRepository cityRepository;
    private final CatalogProperties catalogProperties;

    @Transactional(readOnly = true)
    public ShowDetailsResponse details(Long showId) {
        return showRepository.findDetailsById(showId)
                .map(ShowDetailsResponse::from)
                .orElseThrow(() -> new NotFoundException("Show not found"));
    }

    @Transactional(readOnly = true)
    public List<SeatMapEntry> seatMap(Long showId) {
        if (!showRepository.existsById(showId)) {
            throw new NotFoundException("Show not found");
        }
        return showSeatRepository.findSeatMap(showId);
    }

    @Transactional(readOnly = true)
    public List<MovieResponse> moviesInCity(Long cityId) {
        if (!cityRepository.existsById(cityId)) {
            throw new NotFoundException("City not found");
        }
        return showRepository.findMoviesWithUpcomingShows(cityId, Instant.now()).stream()
                .map(MovieResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<VenueShows> showsForMovie(Long movieId, Long cityId, LocalDate date) {
        if (!movieRepository.existsById(movieId)) {
            throw new NotFoundException("Movie not found");
        }
        if (!cityRepository.existsById(cityId)) {
            throw new NotFoundException("City not found");
        }

        // The customer's date is a local day: turn it into a UTC range [dayStart, dayEnd)
        ZoneId zone = catalogProperties.timeZone();
        LocalDate day = (date != null) ? date : LocalDate.now(zone);
        Instant dayStart = day.atStartOfDay(zone).toInstant();
        Instant dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant();

        // Never list shows that have already started
        Instant now = Instant.now();
        Instant from = dayStart.isAfter(now) ? dayStart : now;
        if (!from.isBefore(dayEnd)) {
            return List.of();                     // a date in the past
        }

        Map<Long, VenueShows> byVenue = new LinkedHashMap<>();   // keeps the query's venue order
        for (Show show : showRepository.findForMovieInCity(movieId, cityId, from, dayEnd)) {
            Screen screen = show.getScreen();
            Venue venue = screen.getVenue();
            byVenue.computeIfAbsent(venue.getId(),
                            id -> new VenueShows(id, venue.getName(), venue.getAddress(), new ArrayList<>()))
                    .shows()
                    .add(new ShowSlot(show.getId(), show.getStartTime(), screen.getId(), screen.getName()));
        }
        return List.copyOf(byVenue.values());
    }
}