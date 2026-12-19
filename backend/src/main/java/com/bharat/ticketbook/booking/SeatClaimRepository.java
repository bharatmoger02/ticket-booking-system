package com.bharat.ticketbook.booking;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.util.List;
import java.util.UUID;

/** The race-safe seat claim from design doc §3.2. Plain SQL because it needs UPDATE ... RETURNING. */
@Repository
@RequiredArgsConstructor
public class SeatClaimRepository {

    public record ClaimedSeat(Long showSeatId, Long seatId, BigDecimal price) {}

    private static final String CLAIM_SQL = """
            UPDATE show_seats
            SET    status = 'HELD', booking_id = ?
            WHERE  show_id = ?
              AND  id = ANY(?)
              AND  status = 'AVAILABLE'
            RETURNING id, seat_id, price
            """;

    private final JdbcTemplate jdbc;

    /** Returns only the seats this call actually won. Fewer than requested = someone else got the rest. */
    public List<ClaimedSeat> claim(Long showId, UUID bookingId, List<Long> showSeatIds) {
        return jdbc.query(connection -> {
                    PreparedStatement ps = connection.prepareStatement(CLAIM_SQL);
                    ps.setObject(1, bookingId);
                    ps.setLong(2, showId);
                    ps.setArray(3, connection.createArrayOf("bigint", showSeatIds.toArray()));
                    return ps;
                },
                (rs, rowNum) -> new ClaimedSeat(rs.getLong("id"), rs.getLong("seat_id"), rs.getBigDecimal("price")));
    }
}