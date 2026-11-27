package com.cinema.booking.adapter.in.scheduling;

import com.cinema.booking.application.port.in.ExpireHoldsUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "booking.expiration.enabled", havingValue = "true", matchIfMissing = true)
class ExpireHoldsScheduler {

    private static final Logger log = LoggerFactory.getLogger(ExpireHoldsScheduler.class);
    private final ExpireHoldsUseCase expireHoldsUseCase;

    public ExpireHoldsScheduler(ExpireHoldsUseCase expireHoldsUseCase) {
        this.expireHoldsUseCase = expireHoldsUseCase;
    }

    @Scheduled(fixedDelayString = "${booking.expiration.interval}")
    void run() {
        int expired = expireHoldsUseCase.expireHolds();
        if (expired > 0) {
            log.info("{} holds expirados", expired);
        }
    }
}
