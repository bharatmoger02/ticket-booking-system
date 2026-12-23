package com.bharat.ticketbook.payment;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/** Takes a lease on refunds to request (§3.4 refund worker). Commits before the gateway is called. */
@Service
@RequiredArgsConstructor
public class RefundClaimService {

    private final JdbcTemplate jdbc;

    public record RefundClaim(UUID paymentId, String gatewayPaymentId) {}

    @Transactional
    public List<RefundClaim> claimBatch(int limit, Duration retryAfter) {
        OffsetDateTime leaseExpiredBefore = OffsetDateTime.now(ZoneOffset.UTC).minus(retryAfter);

        // One statement: pick (skipping rows others hold), stamp the lease, return what we took
        return jdbc.query("""
                UPDATE payments SET refund_requested_at = now()
                WHERE  id IN (
                    SELECT id FROM payments
                    WHERE  status = 'REFUND_PENDING'
                      AND  (refund_requested_at IS NULL OR refund_requested_at < ?)
                    ORDER  BY updated_at
                    LIMIT  ?
                    FOR UPDATE SKIP LOCKED)
                RETURNING id, gateway_payment_id
                """,
                (rs, n) -> new RefundClaim(rs.getObject("id", UUID.class), rs.getString("gateway_payment_id")),
                leaseExpiredBefore, limit);
    }
}