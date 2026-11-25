package com.cinema.booking.application.service;

import com.cinema.booking.application.exception.SessionNotFoundException;
import com.cinema.booking.application.port.in.HoldSeatsCommand;
import com.cinema.booking.application.port.in.HoldSeatsUseCase;
import com.cinema.booking.application.port.out.BookingRepository;
import com.cinema.booking.application.port.out.SessionRepository;
import com.cinema.booking.domain.model.booking.Booking;
import com.cinema.booking.domain.model.booking.BookingId;
import com.cinema.booking.domain.model.booking.BookingPolicy;
import com.cinema.booking.domain.model.session.SeatCode;
import com.cinema.booking.domain.model.session.Session;
import com.cinema.booking.domain.model.session.SessionId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

@Service
public class HoldSeatsService implements HoldSeatsUseCase {

    private final SessionRepository sessionRepository;
    private final BookingRepository bookingRepository;
    private final BookingPolicy policy;
    private final Clock clock;

    public HoldSeatsService(SessionRepository sessionRepository, BookingRepository bookingRepository, BookingPolicy policy, Clock clock) {
        this.sessionRepository = sessionRepository;
        this.bookingRepository = bookingRepository;
        this.policy = policy;
        this.clock = clock;
    }

    @Override
    @Transactional
    public BookingId hold(HoldSeatsCommand command) {
        SessionId sessionId = new SessionId(command.sessionId());
        Session session = sessionRepository.findById(sessionId).orElseThrow(() -> new SessionNotFoundException(sessionId));

        List<SeatCode> seats = command.seatCodes().stream()
                .map(SeatCode::new).toList();

        Booking booking = Booking.hold(session, seats, policy.holdDuration(), clock);

        bookingRepository.save(booking);
        return booking.getId();
    }
}
