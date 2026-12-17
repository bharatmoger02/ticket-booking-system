package com.bharat.ticketbook.show;

import com.bharat.ticketbook.catalog.SeatType;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;

public record ShowRequest(
        @NotNull Long movieId,
        @NotNull Long screenId,
        @NotNull @Future OffsetDateTime startTime,
        @NotEmpty Map<@NotNull SeatType,
                @NotNull @DecimalMin("0.00") @Digits(integer = 8, fraction = 2) BigDecimal> pricing
) {
}