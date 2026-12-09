package com.bharat.ticketbook.catalog;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "seats")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Seat {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "seats_seq_gen")
    @SequenceGenerator(name = "seats_seq_gen", sequenceName = "seats_seq", allocationSize = 50)
    @Setter(AccessLevel.NONE)
    private Long id;

    @Column(nullable = false)
    private Integer seatNumber;

    @Column(nullable = false, length = 5)
    private String rowLabel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SeatType seatType;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "screen_id", nullable = false)
    private Screen screen;

    public Seat(Screen screen, String rowLabel, Integer seatNumber, SeatType seatType) {
        this.rowLabel = rowLabel;
        this.screen = screen;
        this.seatNumber = seatNumber;
        this.seatType = seatType;
    }
}
