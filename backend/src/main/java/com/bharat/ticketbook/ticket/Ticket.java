package com.bharat.ticketbook.ticket;

import com.bharat.ticketbook.booking.Booking;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tickets")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Ticket {
    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(nullable = false, length = 64)
    private String uniqueCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TicketStatus status;

    @Column(nullable = false)
    private Instant issuedAt;

    private Instant checkedInAt;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false, unique = true)
    private Booking booking;

    public Ticket(Booking booking, String uniqueCode) {
        this.booking = booking;
        this.uniqueCode = uniqueCode;
        this.status = TicketStatus.ACTIVE;
        this.issuedAt = Instant.now();
    }
}
