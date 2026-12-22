package com.bharat.ticketbook.ticket;

import com.bharat.ticketbook.booking.BookingDetailsResponse;
import com.bharat.ticketbook.booking.BookingQueryService;
import com.bharat.ticketbook.common.error.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TicketQueryService {

    private final BookingQueryService bookingQueryService;
    private final TicketRepository ticketRepository;

    @Transactional(readOnly = true)
    public TicketResponse myTicket(UUID userId, UUID bookingId) {
        // Owner check first: someone else's booking → 404 before we reveal anything about tickets
        BookingDetailsResponse booking = bookingQueryService.myBooking(userId, bookingId);

        Ticket ticket = ticketRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new NotFoundException("This booking has no ticket (status "
                        + booking.booking().status() + "). A ticket is issued once payment succeeds."));

        return new TicketResponse(ticket.getId(), ticket.getUniqueCode(), ticket.getStatus(),
                ticket.getIssuedAt(), ticket.getCheckedInAt(), booking);
    }
}