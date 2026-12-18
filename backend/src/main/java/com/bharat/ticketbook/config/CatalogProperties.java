package com.bharat.ticketbook.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.ZoneId;

/** The time zone in which customers' dates ("shows on 10 Jan") are meant. */
@ConfigurationProperties(prefix = "app.catalog")
public record CatalogProperties(ZoneId timeZone) {
}