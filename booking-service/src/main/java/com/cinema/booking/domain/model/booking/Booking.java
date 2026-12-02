package com.cinema.booking.domain.model.booking;

import com.cinema.booking.domain.exception.DomainException;
import com.cinema.booking.domain.exception.InvalidBookingStateException;
import com.cinema.booking.domain.model.session.SeatCode;
import com.cinema.booking.domain.model.session.Session;
import com.cinema.booking.domain.model.session.SessionId;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

public class Booking {

    private final BookingId id;
    private final SessionId sessionId;
    private final Set<SeatCode> seats;
    private final Instant expiresAt;
    private BookingStatus status;

    private Booking(BookingId id, SessionId sessionId, List<SeatCode> seats, BookingStatus status, Instant expiresAt) {
        this.id = Objects.requireNonNull(id);
        this.sessionId = Objects.requireNonNull(sessionId);
        this.status = Objects.requireNonNull(status);
        this.expiresAt = Objects.requireNonNull(expiresAt);
        Objects.requireNonNull(seats);
        if (seats.isEmpty()) {
            throw new DomainException("A reserva deve ter ao menos um assento");
        }
        Set<SeatCode> unique = new LinkedHashSet<>(seats);
        if (unique.size() != seats.size()) {
            throw new DomainException("A reserva não pode ter assentos repetidos");
        }
        this.seats = Collections.unmodifiableSet(unique);
    }

    public static Booking hold(Session session, List<SeatCode> seats, Duration holdDuration, Clock clock) {
        Instant now = clock.instant();

        if (!now.isBefore(session.getStartsAt())) {
            throw new DomainException("A sessão já começou");
        }

        List<String> unknown = seats.stream()
                .filter(seat -> !session.getSeats().contains(seat))
                .map(SeatCode::value)
                .toList();

        if (!unknown.isEmpty()) {
            throw new DomainException("Assentos inexistentes na sessão: " + unknown);
        }

        return new Booking(BookingId.generate(), session.getId(), seats, BookingStatus.HELD, now.plus(holdDuration));
    }

    public void expire(Clock clock) {
        if (status != BookingStatus.HELD) {
            throw new InvalidBookingStateException("Só reservas em HELD podem expirar (status atual: " + status + ")");
        }
        if (clock.instant().isBefore(expiresAt)) {
            throw new InvalidBookingStateException("A reserva ainda não venceu");
        }
        status = BookingStatus.EXPIRED;
    }

    public void cancel() {
        if (status == BookingStatus.CANCELLED) {
            return;
        }

        if (status != BookingStatus.HELD) {
            throw new InvalidBookingStateException(
                    "Só reservas em HELD podem ser canceladas (status atual: " + status + ")"
            );
        }

        status = BookingStatus.CANCELLED;
    }

    public PaymentRequested requestPayment(Session session, Clock clock) {
        Instant occurredAt = clock.instant();

        if (!sessionId.equals(session.getId())) {
            throw new IllegalArgumentException("A sessão não é a mesma da reserva");
        }

        if (status != BookingStatus.HELD) {
            throw new InvalidBookingStateException(
                    "Só reservas em HELD podem ser pagas (status atual: " + status + ")"
            );
        }
        if (!occurredAt.isBefore(expiresAt)) {
            throw new InvalidBookingStateException("O prazo da reserva venceu");
        }

        status = BookingStatus.PAYMENT_PENDING;

        return new PaymentRequested(id, session.getPrice().times(seats.size()), occurredAt);
    }

    public static Booking restore(BookingId id, SessionId sessionId, List<SeatCode> seats,
                                  BookingStatus status, Instant expiresAt) {
        return new Booking(id, sessionId, seats, status, expiresAt);
    }

    public BookingId getId() {
        return id;
    }

    public SessionId getSessionId() {
        return sessionId;
    }

    public Set<SeatCode> getSeats() {
        return seats;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
