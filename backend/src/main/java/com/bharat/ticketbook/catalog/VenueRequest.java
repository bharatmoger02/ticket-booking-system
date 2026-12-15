package com.bharat.ticketbook.catalog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record VenueRequest(
        @NotNull Long cityId,
        @NotBlank @Size(max = 150) String name,
        @NotBlank @Size(max = 500) String address
) {
    public VenueRequest {
        name = name == null ? null : name.strip();
        address = address == null ? null : address.strip();
    }
}