package com.bharat.ticketbook.ticket;

import com.bharat.ticketbook.booking.BookingSeatRepository;
import com.bharat.ticketbook.common.error.ConflictException;
import com.bharat.ticketbook.common.error.NotFoundException;
import com.bharat.ticketbook.config.CheckInProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Gate check-in (§3.6): one compare-and-set decides; a rejection is explained afterwards. */
@Service
@RequiredArgsConstructor
public class CheckInService {

    private final JdbcTemplate jdbc;
    private final BookingSeatRepository bookingSeatRepository;
    private final CheckInProperties checkInProperties;

    private record Admitted(UUID ticketId, UUID bookingId, String movieTitle, String screenName,
                            Instant startTime, Instant checkedInAt) {}

    private record TicketState(String status, Instant checkedInAt, Instant startTime, Instant endTime, Instant dbNow) {}

    @Transactional
    public CheckInResponse checkIn(String rawCode) {
        String code = rawCode.strip();                                       // scanners can add a newline
        String opensBefore = checkInProperties.opensBefore().toString();     // "PT1H": Postgres reads ISO-8601 intervals

        // ACTIVE + inside the window → USED. Two gates at once: the second waits for the row lock,
        // re-checks status = 'ACTIVE' against the committed row, and updates 0 rows.
        List<Admitted> admitted = jdbc.query("""
                UPDATE tickets t SET status = 'USED', checked_in_at = now()
                FROM   bookings b
                JOIN   shows   s  ON s.id  = b.show_id
                JOIN   movies  m  ON m.id  = s.movie_id
                JOIN   screens sc ON sc.id = s.screen_id
                WHERE  t.booking_id  = b.id
                  AND  t.unique_code = ?
                  AND  t.status      = 'ACTIVE'
                  AND  now() >= s.start_time - ?::interval
                  AND  now() <  s.end_time
                RETURNING t.id, t.booking_id, m.title, sc.name, s.start_time, t.checked_in_at
                """,
                (rs, n) -> new Admitted(
                        rs.getObject("id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getString("title"),
                        rs.getString("name"),
                        instant(rs, "start_time"),
                        instant(rs, "checked_in_at")),
                code, opensBefore);

        if (admitted.isEmpty()) {
            throw rejection(code);
        }

        Admitted a = admitted.getFirst();
        List<String> seats = bookingSeatRepository.findSeatsOfBooking(a.bookingId()).stream()
                .map(s -> s.rowLabel() + s.seatNumber())
                .toList();
        return new CheckInResponse(a.ticketId(), a.bookingId(), a.movieTitle(), a.screenName(),
                a.startTime(), a.checkedInAt(), seats);
    }

    /** 0 rows updated: read the ticket to tell staff why. This statement sees what a winning gate committed. */
    private RuntimeException rejection(String code) {
        List<TicketState> found = jdbc.query("""
                SELECT t.status, t.checked_in_at, s.start_time, s.end_time, now() AS db_now
                FROM   tickets  t
                JOIN   bookings b ON b.id = t.booking_id
                JOIN   shows    s ON s.id = b.show_id
                WHERE  t.unique_code = ?
                """,
                (rs, n) -> new TicketState(rs.getString("status"), instant(rs, "checked_in_at"),
                        instant(rs, "start_time"), instant(rs, "end_time"), instant(rs, "db_now")),
                code);

        if (found.isEmpty()) {
            return new NotFoundException("Unknown ticket code");
        }
        TicketState t = found.getFirst();
        return switch (t.status()) {
            case "USED" -> new CheckInRejectedException(CheckInRejection.ALREADY_USED, "Ticket already used")
                    .with("checkedInAt", t.checkedInAt());
            case "VOID" -> new CheckInRejectedException(CheckInRejection.CANCELLED, "This booking was cancelled");
            default -> {
                // Still ACTIVE, so the time window refused it. now() is the same instant the UPDATE used:
                // both statements run in one transaction, so the explanation can't disagree with the decision.
                Instant opensAt = t.startTime().minus(checkInProperties.opensBefore());
                if (t.dbNow().isBefore(opensAt)) {
                    yield new CheckInRejectedException(CheckInRejection.TOO_EARLY, "Check-in has not opened yet")
                            .with("opensAt", opensAt);
                }
                if (!t.dbNow().isBefore(t.endTime())) {
                    yield new CheckInRejectedException(CheckInRejection.SHOW_ENDED, "This show has ended");
                }
                yield new ConflictException("Ticket could not be checked in, please scan again");
            }
        };
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}