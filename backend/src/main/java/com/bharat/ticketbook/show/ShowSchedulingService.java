package com.bharat.ticketbook.show;

import com.bharat.ticketbook.catalog.*;
import com.bharat.ticketbook.common.error.BadRequestException;
import com.bharat.ticketbook.common.error.ConflictException;
import com.bharat.ticketbook.common.error.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ShowSchedulingService {

    private final MovieRepository movieRepository;
    private final ScreenRepository screenRepository;
    private final SeatRepository seatRepository;
    private final ShowRepository showRepository;
    private final ShowPricingRepository showPricingRepository;
    private final ShowSeatRepository showSeatRepository;

    @Transactional
    public ShowResponse schedule(ShowRequest request) {
        Movie movie = movieRepository.findById(request.movieId())
                .orElseThrow(() -> new NotFoundException("Movie not found"));
        Screen screen = screenRepository.findById(request.screenId())
                .orElseThrow(() -> new NotFoundException("Screen not found"));

        List<Seat> seats = seatRepository.findByScreenId(screen.getId());
        if (seats.isEmpty()) {
            throw new ConflictException("This screen has no seat layout yet");
        }

        // §3.7: a price for every seat type on the screen, and none for types it doesn't have
        Set<SeatType> typesOnScreen = EnumSet.noneOf(SeatType.class);
        seats.forEach(seat -> typesOnScreen.add(seat.getSeatType()));
        Map<SeatType, BigDecimal> pricing = new EnumMap<>(request.pricing());

        Set<SeatType> missing = EnumSet.copyOf(typesOnScreen);
        missing.removeAll(pricing.keySet());
        if (!missing.isEmpty()) {
            throw new BadRequestException("No price given for seat types " + missing);
        }
        Set<SeatType> extra = EnumSet.noneOf(SeatType.class);
        extra.addAll(pricing.keySet());
        extra.removeAll(typesOnScreen);
        if (!extra.isEmpty()) {
            throw new BadRequestException("This screen has no seats of types " + extra);
        }

        // Flush now: an overlap fails here (§3.1), before we build hundreds of show_seats
        Show show = showRepository.saveAndFlush(
                new Show(movie, screen, request.startTime().toInstant()));

        pricing.forEach((type, price) ->
                showPricingRepository.save(new ShowPricing(show, type, price)));

        List<ShowSeat> showSeats = seats.stream()
                .map(seat -> new ShowSeat(show, seat, pricing.get(seat.getSeatType())))
                .toList();
        showSeatRepository.saveAllAndFlush(showSeats);   // batched, like the seat layout

        return new ShowResponse(show.getId(), movie.getId(), screen.getId(),
                show.getStartTime(), show.getEndTime(), showSeats.size(), pricing);
    }
}