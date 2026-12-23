package com.bharat.ticketbook.payment;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RefundJob {

    private final RefundWorker refundWorker;

    @Scheduled(fixedDelayString = "${app.payment.refund-interval}")
    public void run() {
        refundWorker.runOnce();
    }
}