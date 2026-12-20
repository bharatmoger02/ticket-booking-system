package com.bharat.ticketbook.booking;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class HoldExpiryJob {

    private static final int BATCH_SIZE = 200;

    private final HoldExpiryService holdExpiryService;

    @Scheduled(fixedDelayString = "${app.booking.expiry-interval}")
    public void run() {
        int expired = holdExpiryService.expireBatch(BATCH_SIZE);
        if (expired > 0) {
            log.info("Released {} expired seat holds", expired);
        }
    }
}