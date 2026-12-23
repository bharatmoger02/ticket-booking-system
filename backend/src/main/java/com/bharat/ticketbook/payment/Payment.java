package com.bharat.ticketbook.payment;

import com.bharat.ticketbook.booking.Booking;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.UuidGenerator;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Payment {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private PaymentMethod method;                 // null until the gateway reports it

    @Column(nullable = false, length = 100)
    private String gatewayOrderId;

    @Column(length = 100)
    private String gatewayPaymentId;              // null until the success webhook

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private PaymentReviewReason reviewReason;     // null = nothing to review

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    private Instant refundRequestedAt;

    public Payment(Booking booking, BigDecimal amount, String gatewayOrderId) {
        this.booking = booking;
        this.amount = amount;
        this.gatewayOrderId = gatewayOrderId;
        this.status = PaymentStatus.INITIATED;
    }
}