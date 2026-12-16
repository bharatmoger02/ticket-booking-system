package com.bharat.ticketbook.catalog;

import com.bharat.ticketbook.catalog.SeatLayoutRequest.RowRequest;
import com.bharat.ticketbook.common.error.ConflictException;
import com.bharat.ticketbook.common.error.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SeatLayoutService {

    private final ScreenRepository screenRepository;
    private final SeatRepository seatRepository;

    @Transactional
    public SeatLayoutResponse create(Long screenId, SeatLayoutRequest request) {
        // Locks the screen row until commit: a parallel request for the same screen waits here
        Screen screen = screenRepository.findByIdForUpdate(screenId)
                .orElseThrow(() -> new NotFoundException("Screen not found"));

        if (seatRepository.existsByScreenId(screenId)) {
            throw new ConflictException("This screen already has a seat layout");
        }

        Set<String> seenRows = new HashSet<>();
        List<Seat> seats = new ArrayList<>();
        for (RowRequest row : request.rows()) {
            if (!seenRows.add(row.rowLabel())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Row " + row.rowLabel() + " appears more than once");
            }
            for (int number = 1; number <= row.seatCount(); number++) {
                seats.add(new Seat(screen, row.rowLabel(), number, row.seatType()));
            }
        }

        seatRepository.saveAllAndFlush(seats);   // batched: ~3 sequence calls + 3 insert batches for 150 seats

        Map<SeatType, Long> byType = seats.stream().collect(Collectors.groupingBy(
                Seat::getSeatType, () -> new EnumMap<>(SeatType.class), Collectors.counting()));
        return new SeatLayoutResponse(screenId, seats.size(), byType);
    }
}