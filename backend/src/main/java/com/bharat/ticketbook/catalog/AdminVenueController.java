package com.bharat.ticketbook.catalog;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/admin/venues")
@RequiredArgsConstructor
public class AdminVenueController {

    private final VenueService venueService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public VenueResponse create(@Valid @RequestBody VenueRequest request) {
        return venueService.create(request);
    }

    @PutMapping("/{venueId}")
    public VenueResponse update(@PathVariable Long venueId, @Valid @RequestBody VenueRequest request) {
        return venueService.update(venueId, request);
    }

     @GetMapping
    public List<VenueResponse> list() {
        return venueService.list();
    }
}