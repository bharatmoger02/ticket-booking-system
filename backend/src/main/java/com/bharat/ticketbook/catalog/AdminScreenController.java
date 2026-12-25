package com.bharat.ticketbook.catalog;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/admin/screens")
@RequiredArgsConstructor
public class AdminScreenController {

    private final ScreenService screenService;
    private final SeatLayoutService seatLayoutService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ScreenResponse create(@Valid @RequestBody ScreenRequest request) {
        return screenService.create(request);
    }

    @PutMapping("/{screenId}")
    public ScreenResponse update(@PathVariable Long screenId, @Valid @RequestBody ScreenRequest request) {
        return screenService.update(screenId, request);
    }

    @PostMapping("/{screenId}/seats")
    @ResponseStatus(HttpStatus.CREATED)
    public SeatLayoutResponse createSeatLayout(@PathVariable Long screenId,
                                               @Valid @RequestBody SeatLayoutRequest request) {
        return seatLayoutService.create(screenId, request);
    }

    @GetMapping
    public List<ScreenListItem> list() {
        return screenService.list();
    }
}