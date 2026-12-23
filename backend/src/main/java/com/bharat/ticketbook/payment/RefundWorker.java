package com.bharat.ticketbook.payment;

import com.bharat.ticketbook.config.PaymentProperties;
import com.bharat.ticketbook.payment.RefundClaimService.RefundClaim;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/** Asks the gateway to refund each claimed payment. Deliberately NOT @Transactional: no DB work during HTTP. */
@Slf4j
@Component
@RequiredArgsConstructor
public class RefundWorker {

    private static final int BATCH_SIZE = 50;

    private final RefundClaimService claimService;
    private final PaymentGateway paymentGateway;
    private final PaymentProperties paymentProperties;

    /** Returns how many refunds were requested successfully. */
    public int runOnce() {
        List<RefundClaim> claims = claimService.claimBatch(BATCH_SIZE, paymentProperties.refundRetryAfter());
        int requested = 0;
        for (RefundClaim claim : claims) {
            try {
                // payments.id as the idempotency key: a retry after a crash can never refund twice
                String refundId = paymentGateway.refund(claim.gatewayPaymentId(), claim.paymentId().toString());
                log.info("Refund {} requested for payment {}", refundId, claim.paymentId());
                requested++;
            } catch (RuntimeException e) {
                // Leave it: the lease runs out after refund-retry-after and the next run tries again
                log.warn("Refund request failed for payment {}, will retry", claim.paymentId(), e);
            }
        }
        return requested;
    }
}