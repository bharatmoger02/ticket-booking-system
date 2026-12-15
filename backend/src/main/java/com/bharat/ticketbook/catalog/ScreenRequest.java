package com.bharat.ticketbook.catalog;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record ScreenRequest(
        @NotNull Long venueId,
        @NotBlank @Size(max = 50) String name,
        @PositiveOrZero @Max(240) Integer cleaningBufferMinutes   // optional; null -> default 15
) {
    public ScreenRequest {
        name = name == null ? null : name.strip();
    }
}