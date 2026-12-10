package com.bharat.ticketbook.booking;

import com.bharat.ticketbook.catalog.Seat;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Entity
@Table(name = "booking_seats")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BookingSeat {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "booking_seats_seq_gen")
    @SequenceGenerator(name = "booking_seats_seq_gen", sequenceName = "booking_seats_seq", allocationSize = 50)
    private Long id;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal pricePaid;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "seat_id", nullable = false)
    private Seat seat;

    public BookingSeat(BigDecimal pricePaid, Booking booking, Seat seat) {
        this.pricePaid = pricePaid;
        this.booking = booking;
        this.seat = seat;
    }
}