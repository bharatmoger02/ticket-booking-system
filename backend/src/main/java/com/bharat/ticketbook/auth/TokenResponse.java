package com.bharat.ticketbook.auth;

public record TokenResponse(
        String accessToken,
        String tokenType,     // always "Bearer"
        long expiresIn        // seconds until the token stops working
) {
}