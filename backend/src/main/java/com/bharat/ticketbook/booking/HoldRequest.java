package com.bharat.ticketbook.booking;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record HoldRequest(
        @NotEmpty @Size(max = 10) List<@NotNull Long> showSeatIds
) {
}