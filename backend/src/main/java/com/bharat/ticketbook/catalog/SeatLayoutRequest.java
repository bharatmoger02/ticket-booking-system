package com.bharat.ticketbook.catalog;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;
import java.util.Locale;

public record SeatLayoutRequest(
        @NotEmpty @Size(max = 50) List<@Valid @NotNull RowRequest> rows
) {
    public record RowRequest(
            @NotNull @Pattern(regexp = "[A-Z]{1,5}", message = "must be 1 to 5 letters") String rowLabel,
            @NotNull @Min(1) @Max(100) Integer seatCount,
            @NotNull SeatType seatType
    ) {
        public RowRequest {
            rowLabel = rowLabel == null ? null : rowLabel.strip().toUpperCase(Locale.ROOT);
        }
    }
}