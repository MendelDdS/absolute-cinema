package com.cinema.booking.application.service;

import com.cinema.booking.application.port.in.ExpireHoldsUseCase;
import com.cinema.booking.application.port.out.BookingRepository;
import com.cinema.booking.domain.model.booking.Booking;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

@Service
public class ExpireHoldsService implements ExpireHoldsUseCase {

    private static final int BATCH_SIZE = 100;

    private final BookingRepository bookingRepository;
    private final Clock clock;

    public ExpireHoldsService(BookingRepository bookingRepository, Clock clock) {
        this.bookingRepository = bookingRepository;
        this.clock = clock;
    }

    @Override
    @Transactional
    public int expireHolds() {
        List<Booking> holds = bookingRepository.findExpiredHolds(clock.instant(), BATCH_SIZE);
        for (Booking booking : holds) {
            booking.expire(clock);
            bookingRepository.save(booking);
        }
        return holds.size();
    }
}
