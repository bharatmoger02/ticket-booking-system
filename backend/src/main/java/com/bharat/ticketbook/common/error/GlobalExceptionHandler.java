package com.bharat.ticketbook.common.error;

import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    /** Database constraint name -> message safe to show to the client. */
    private static final Map<String, String> CONSTRAINT_MESSAGES = Map.ofEntries(
            Map.entry("idx_users_email_lower", "Email is already registered"),
            Map.entry("uq_users_phone", "Phone number is already registered"),
            Map.entry("no_overlapping_shows_per_screen", "This show overlaps another show on the same screen"),
            Map.entry ("idx_cities_name_state_lower", "This city already exists in that state"),
            Map.entry ("idx_venues_city_name_lower", "A venue with this name already exists in this city"),
            Map.entry("idx_screens_venue_name_lower", "A screen with this name already exists in this venue"),
            Map.entry("uq_seats_screen_row_num", "This screen already has a seat layout"),
            Map.entry("idx_movies_title_lang_date_lower", "This movie already exists for that language and release date")
    );

    /** 400: @Valid failed on a request body. Lists the problem for each field. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {

        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(fe -> errors.putIfAbsent(fe.getField(), fe.getDefaultMessage()));

        ProblemDetail body = ex.getBody();
        body.setDetail("Request validation failed");
        body.setProperty("errors", errors);
        return handleExceptionInternal(ex, body, headers, status, request);
    }

    /** 409: a unique, exclusion or other database constraint rejected the write. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail handleDataIntegrity(DataIntegrityViolationException ex) {
        String constraint = constraintName(ex);
        String message = constraint == null ? null : CONSTRAINT_MESSAGES.get(constraint);

        if (message == null) {
            log.warn("Unmapped data integrity violation (constraint={})", constraint, ex);
            message = "The request conflicts with existing data";
        }
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, message);
    }

    /** 500: anything we didn't expect. Log everything, reveal nothing. */
    @ExceptionHandler(Exception.class)
    ProblemDetail handleUnexpected(Exception ex) throws Exception {
        if (ex instanceof AccessDeniedException || ex instanceof AuthenticationException) {
            throw ex;   // let Spring Security turn these into 403 / 401
        }
        log.error("Unexpected error", ex);
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred");
    }

    private static final Pattern CONSTRAINT_IN_MESSAGE = Pattern.compile("constraint \"([^\"]+)\"");

    private static String constraintName(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t instanceof ConstraintViolationException cve && cve.getConstraintName() != null) {
                return cve.getConstraintName();
            }
            // Fallback: Postgres puts the name in its message, e.g.
            // 'conflicting key value violates exclusion constraint "no_overlapping_shows_per_screen"'
            if (t instanceof SQLException sql && sql.getMessage() != null) {
                Matcher m = CONSTRAINT_IN_MESSAGE.matcher(sql.getMessage());
                if (m.find()) {
                    return m.group(1);
                }
            }
        }
        return null;
    }

    /** 409: lost a lock race, e.g. a deadlock between two overlapping seat holds (§3.2). */
    @ExceptionHandler(PessimisticLockingFailureException.class)
    ProblemDetail handleLockFailure(PessimisticLockingFailureException ex) {
        log.info("Lock conflict; the client should refresh and retry", ex);
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "One or more seats were just taken. Please refresh the seat map.");
    }
}