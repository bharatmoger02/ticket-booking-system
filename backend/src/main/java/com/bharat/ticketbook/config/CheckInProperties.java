package com.bharat.ticketbook.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** §3.6: how long before the show the gate opens. Must not exceed app.booking.cancellation-cutoff. */
@ConfigurationProperties(prefix = "app.checkin")
public record CheckInProperties(Duration opensBefore) {
}