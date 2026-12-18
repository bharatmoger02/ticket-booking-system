package com.bharat.ticketbook.show;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/shows")
@RequiredArgsConstructor
public class ShowController {

    private final ShowQueryService showQueryService;

    @GetMapping("/{showId}")
    public ShowDetailsResponse details(@PathVariable Long showId) {
        return showQueryService.details(showId);
    }

    @GetMapping("/{showId}/seats")
    public List<SeatMapEntry> seats(@PathVariable Long showId) {
        return showQueryService.seatMap(showId);
    }
}