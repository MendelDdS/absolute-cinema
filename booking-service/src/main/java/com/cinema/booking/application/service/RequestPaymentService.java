package com.cinema.booking.application.service;

import com.cinema.booking.application.exception.BookingNotFoundException;
import com.cinema.booking.application.port.in.RequestPaymentUseCase;
import com.cinema.booking.application.port.out.BookingEventPublisher;
import com.cinema.booking.application.port.out.BookingRepository;
import com.cinema.booking.application.port.out.SessionRepository;
import com.cinema.booking.domain.model.booking.Booking;
import com.cinema.booking.domain.model.booking.BookingId;
import com.cinema.booking.domain.model.booking.PaymentRequested;
import com.cinema.booking.domain.model.session.Session;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

@Service
public class RequestPaymentService implements RequestPaymentUseCase {

    private final BookingRepository bookingRepository;
    private final SessionRepository sessionRepository;
    private final BookingEventPublisher eventPublisher;
    private final Clock clock;

    public RequestPaymentService(BookingRepository bookingRepository, SessionRepository sessionRepository, BookingEventPublisher eventPublisher, Clock clock) {
        this.bookingRepository = bookingRepository;
        this.sessionRepository = sessionRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void requestPayment(BookingId id) {
        Booking booking = bookingRepository.findByIdForUpdate(id).orElseThrow(() -> new BookingNotFoundException(id));
        Session session = sessionRepository.findById(booking.getSessionId()).orElseThrow(() -> new IllegalStateException(
                "Sessão da reserva não encontrada: " + booking.getSessionId().value()
        ));

        PaymentRequested event = booking.requestPayment(session, clock);
        bookingRepository.save(booking);

        eventPublisher.publish(event);
    }
}
