package com.bharat.ticketbook.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.booking")
public record BookingProperties(Duration holdDuration, int maxActiveHolds, Duration cancellationCutoff) {
}