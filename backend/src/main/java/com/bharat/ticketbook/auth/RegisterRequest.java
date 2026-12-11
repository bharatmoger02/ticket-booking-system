package com.bharat.ticketbook.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(

        @NotBlank @Size(max = 100)
        String name,

        @NotBlank @Email @Size(max = 255)
        String email,

        @NotBlank @Size(min = 8, max = 72)
        String password,

        // Optional. Blank input has already become null (see constructor), and null skips @Pattern.
        @Pattern(regexp = "^\\+[1-9]\\d{6,14}$",
                message = "must be in E.164 format, e.g. +919876543210")
        String phone
) {

        /** Runs while the JSON is turned into this object, before @Valid checks anything. */
        public RegisterRequest {
                name = trim(name);
                email = trim(email);
                phone = (phone == null || phone.isBlank()) ? null : phone.trim();
                // password is deliberately NOT trimmed: spaces may be part of it
        }

        private static String trim(String value) {
                return value == null ? null : value.trim();
        }
}