package com.bharat.ticketbook.catalog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body for creating or updating a city (admin). */
public record CityRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Size(max = 100) String state
) {
    public CityRequest {
        // " Pune " and "Pune" must be the same city, or the unique constraint is useless
        name = name == null ? null : name.strip();
        state = state == null ? null : state.strip();
    }
}