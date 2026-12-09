package com.bharat.ticketbook.show;

import com.bharat.ticketbook.catalog.SeatType;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Entity
@Table(name = "show_pricing")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ShowPricing {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "show_pricing_seq_gen")
    @SequenceGenerator(name = "show_pricing_seq_gen", sequenceName = "show_pricing_seq", allocationSize = 50)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SeatType seatType;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "show_id", nullable = false)
    private Show show;

    public ShowPricing(Show show, SeatType seatType, BigDecimal price) {
        this.show = show;
        this.seatType = seatType;
        this.price = price;
    }
}