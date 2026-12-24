package com.bharat.ticketbook.ticket;

/** Why a scan was refused (§3.6). Unknown codes are a 404 instead. */
public enum CheckInRejection {
    ALREADY_USED, CANCELLED, TOO_EARLY, SHOW_ENDED
}