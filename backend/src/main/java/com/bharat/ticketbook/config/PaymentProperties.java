package com.bharat.ticketbook.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.payment")
public record PaymentProperties(String webhookSecret, Duration refundInterval, Duration refundRetryAfter) {
}