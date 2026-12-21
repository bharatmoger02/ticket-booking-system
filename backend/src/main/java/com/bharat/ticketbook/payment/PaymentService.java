package com.bharat.ticketbook.payment;

import com.bharat.ticketbook.booking.Booking;
import com.bharat.ticketbook.booking.BookingRepository;
import com.bharat.ticketbook.booking.BookingStatus;
import com.bharat.ticketbook.common.error.ConflictException;
import com.bharat.ticketbook.common.error.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/** Starting a payment (design doc §3.4, "Initiating payment"). */
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final BookingRepository bookingRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentGateway paymentGateway;

    @Transactional
    public PaymentOrderResponse initiate(UUID userId, UUID bookingId) {
        Booking booking = bookingRepository.findByIdAndUserId(bookingId, userId)
                .orElseThrow(() -> new NotFoundException("Booking not found"));

        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new ConflictException("This booking is " + booking.getStatus().name().toLowerCase()
                    + " and can no longer be paid");
        }
        if (!booking.getExpiresAt().isAfter(Instant.now())) {
            throw new ConflictException("Your seat hold has expired. Please select seats again.");
        }

        // The amount comes from the booking, never from the client (§3.7: payments.amount = total_amount)
        GatewayOrder order = paymentGateway.createOrder(booking.getTotalAmount(), booking.getId().toString());
        Payment payment = paymentRepository.save(
                new Payment(booking, booking.getTotalAmount(), order.orderId()));

        return new PaymentOrderResponse(payment.getId(), order.orderId(), order.amount(),
                order.currency(), booking.getExpiresAt());
    }
}