package com.bharat.ticketbook.booking;

import com.bharat.ticketbook.booking.SeatClaimRepository.ClaimedSeat;
import com.bharat.ticketbook.catalog.SeatRepository;
import com.bharat.ticketbook.common.error.BadRequestException;
import com.bharat.ticketbook.common.error.ConflictException;
import com.bharat.ticketbook.common.error.NotFoundException;
import com.bharat.ticketbook.config.BookingProperties;
import com.bharat.ticketbook.show.Show;
import com.bharat.ticketbook.show.ShowRepository;
import com.bharat.ticketbook.user.User;
import com.bharat.ticketbook.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class HoldService {

    private final ShowRepository showRepository;
    private final UserRepository userRepository;
    private final SeatRepository seatRepository;
    private final BookingRepository bookingRepository;
    private final BookingSeatRepository bookingSeatRepository;
    private final SeatClaimRepository seatClaimRepository;
    private final BookingProperties bookingProperties;

    @Transactional
    public HoldResponse hold(UUID userId, Long showId, HoldRequest request) {
        List<Long> ids = request.showSeatIds();
        if (new HashSet<>(ids).size() != ids.size()) {
            throw new BadRequestException("The same seat was requested more than once");
        }

        // 1. Validate (§3.2 step 1)
        Show show = showRepository.findById(showId)
                .orElseThrow(() -> new NotFoundException("Show not found"));
        Instant now = Instant.now();
        if (!show.getStartTime().isAfter(now)) {
            throw new ConflictException("This show has already started");
        }
        long activeHolds = bookingRepository.countByUserIdAndStatusAndExpiresAtAfter(
                userId, BookingStatus.PENDING, now);
        if (activeHolds >= bookingProperties.maxActiveHolds()) {
            throw new ConflictException("You already have " + activeHolds
                    + " seat holds in progress. Complete one or wait for it to expire.");
        }

        // 2. The PENDING booking. Flushed now: the UPDATE below points show_seats.booking_id at it (FK)
        User user = userRepository.getReferenceById(userId);
        Booking booking = bookingRepository.saveAndFlush(
                new Booking(user, show, bookingProperties.holdDuration()));

        // 3. + 4. Claim all seats in one statement; anything less than all = lost race
        List<ClaimedSeat> claimed = seatClaimRepository.claim(showId, booking.getId(), ids);
        if (claimed.size() != ids.size()) {
            throw new ConflictException("One or more seats were just taken. Please refresh the seat map.");
        }

        // 5. Price ledger and total
        BigDecimal total = BigDecimal.ZERO;
        for (ClaimedSeat seat : claimed) {
            bookingSeatRepository.save(new BookingSeat(seat.price(), booking,
                    seatRepository.getReferenceById(seat.seatId())));
            total = total.add(seat.price());
        }
        booking.setTotalAmount(total);

        return new HoldResponse(booking.getId(), booking.getStatus(), booking.getExpiresAt(), total,
                claimed.stream().map(ClaimedSeat::showSeatId).sorted().toList());
    }
}