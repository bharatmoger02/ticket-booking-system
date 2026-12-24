package com.bharat.ticketbook.ticket;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** 409 with a machine-readable "reason" (plus e.g. "checkedInAt") so the gate app can show the right message. */
public class CheckInRejectedException extends ErrorResponseException {

    private final CheckInRejection reason;

    public CheckInRejectedException(CheckInRejection reason, String detail) {
        super(HttpStatus.CONFLICT, ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, detail), null);
        this.reason = reason;
        getBody().setProperty("reason", reason);
    }

    public CheckInRejectedException with(String name, Object value) {
        getBody().setProperty(name, value);
        return this;
    }

    public CheckInRejection reason() {
        return reason;
    }
}