package com.bharat.ticketbook.show;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/shows")
@RequiredArgsConstructor
public class AdminShowController {

    private final ShowSchedulingService showSchedulingService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ShowResponse schedule(@Valid @RequestBody ShowRequest request) {
        return showSchedulingService.schedule(request);
    }
}