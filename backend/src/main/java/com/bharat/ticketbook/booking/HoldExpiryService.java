package com.bharat.ticketbook.booking;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Releases seats of holds whose time ran out (design doc §3.3). */
@Service
@RequiredArgsConstructor
public class HoldExpiryService {

    private final JdbcTemplate jdbc;

    /** Expires at most {@code limit} holds in one transaction. Returns how many it expired. */
    @Transactional
    public int expireBatch(int limit) {
        // 1. Claim a batch. SKIP LOCKED: rows another instance is working on are left to it
        List<UUID> ids = jdbc.queryForList("""
                SELECT id FROM bookings
                WHERE  status = 'PENDING' AND expires_at < now()
                ORDER  BY expires_at
                LIMIT  ?
                FOR UPDATE SKIP LOCKED
                """, UUID.class, limit);

        int expired = 0;
        for (UUID id : ids) {
            // 2. Compare-and-set: only whoever moves PENDING -> EXPIRED may release the seats
            int changed = jdbc.update("""
                    UPDATE bookings SET status = 'EXPIRED', version = version + 1
                    WHERE  id = ? AND status = 'PENDING'
                    """, id);
            if (changed == 1) {
                // 3. Release the seats in the same transaction
                jdbc.update("""
                        UPDATE show_seats SET status = 'AVAILABLE', booking_id = NULL
                        WHERE  booking_id = ? AND status = 'HELD'
                        """, id);
                expired++;
            }
        }
        return expired;
    }
}