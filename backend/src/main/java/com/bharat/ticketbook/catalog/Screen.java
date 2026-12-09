package com.bharat.ticketbook.catalog;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "screens")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Screen {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "screens_seq_gen")
    @SequenceGenerator(name = "screens_seq_gen", sequenceName = "screens_seq", allocationSize = 50)
    @Setter(AccessLevel.NONE)
    private Long id;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(nullable = false)
    private Integer cleaningBufferMinutes = 15;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "venue_id", nullable = false)
    private Venue venue;

    public Screen(String name, Venue venue) {
        this.name = name;
        this.venue = venue;
    }
}