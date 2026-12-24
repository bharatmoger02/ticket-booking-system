package com.bharat.ticketbook.booking;

import com.bharat.ticketbook.common.error.NotFoundException;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BookingQueryService {

    private static final int HISTORY_LIMIT = 50;

    private final BookingRepository bookingRepository;
    private final BookingSeatRepository bookingSeatRepository;

    private static final int PAGE_SIZE = 20;
    @Transactional(readOnly = true)
    public List<BookingSummary> myBookings(UUID userId, int page) {
        return bookingRepository.findSummariesOfUser(userId, PageRequest.of(page, PAGE_SIZE));
    }

    @Transactional(readOnly = true)
    public BookingDetailsResponse myBooking(UUID userId, UUID bookingId) {
        // Someone else's booking is "not found", never "forbidden": 403 would confirm it exists
        BookingSummary booking = bookingRepository.findSummaryOfUser(bookingId, userId)
                .orElseThrow(() -> new NotFoundException("Booking not found"));
        return new BookingDetailsResponse(booking, bookingSeatRepository.findSeatsOfBooking(bookingId));
    }
}