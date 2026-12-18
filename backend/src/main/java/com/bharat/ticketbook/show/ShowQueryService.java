package com.bharat.ticketbook.show;

import com.bharat.ticketbook.common.error.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Read-only queries for customers browsing shows. */
@Service
@RequiredArgsConstructor
public class ShowQueryService {

    private final ShowRepository showRepository;
    private final ShowSeatRepository showSeatRepository;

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
}