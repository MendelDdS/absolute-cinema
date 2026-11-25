package com.cinema.booking.application.service;

import com.cinema.booking.application.exception.SessionNotFoundException;
import com.cinema.booking.application.fake.InMemoryBookingRepository;
import com.cinema.booking.application.fake.InMemorySessionRepository;
import com.cinema.booking.application.port.in.HoldSeatsCommand;
import com.cinema.booking.domain.exception.DomainException;
import com.cinema.booking.domain.model.booking.Booking;
import com.cinema.booking.domain.model.booking.BookingId;
import com.cinema.booking.domain.model.booking.BookingPolicy;
import com.cinema.booking.domain.model.booking.BookingStatus;
import com.cinema.booking.domain.model.session.SeatCode;
import com.cinema.booking.domain.model.session.Session;
import com.cinema.booking.domain.model.session.SessionId;
import com.cinema.booking.domain.model.shared.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HoldSeatsServiceTest {

    private static final Instant STARTS_AT = Instant.parse("2030-01-10T22:00:00Z");
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2030-01-10T21:00:00Z"), ZoneOffset.UTC);

    private final InMemorySessionRepository sessions = new InMemorySessionRepository();
    private final InMemoryBookingRepository bookings = new InMemoryBookingRepository();
    private final HoldSeatsService service =
            new HoldSeatsService(sessions, bookings, new BookingPolicy(Duration.ofMinutes(10)), CLOCK);

    private final SessionId sessionId = new SessionId(UUID.randomUUID());

    @BeforeEach
    void saveSession() {
        sessions.save(Session.register(sessionId, STARTS_AT, Money.of("30.00"),
                List.of(new SeatCode("A1"), new SeatCode("A2"), new SeatCode("B1"))));
    }

    @Test
    @DisplayName("deve reservar os assentos e devolver o id da reserva")
    void holdsSeats() {
        BookingId id = service.hold(new HoldSeatsCommand(sessionId.value(), List.of("A1", "B1")));

        Booking saved = bookings.findById(id).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(BookingStatus.HELD);
        assertThat(saved.getSessionId()).isEqualTo(sessionId);
        assertThat(saved.getSeats()).extracting(SeatCode::value).containsExactlyInAnyOrder("A1", "B1");
        assertThat(saved.getExpiresAt()).isEqualTo(Instant.parse("2030-01-10T21:10:00Z"));
    }

    @Test
    @DisplayName("deve falhar quando a sessão não for encontrada")
    void failsWhenSessionNotFound() {
        UUID unknownId = UUID.randomUUID();

        assertThatThrownBy(() -> service.hold(new HoldSeatsCommand(
                unknownId,
                List.of("A1")
        ))).isInstanceOf(SessionNotFoundException.class)
                .hasMessageContaining(unknownId.toString());
    }

    @Test
    @DisplayName("deve falhar ao tentar reservar com código de assento inválido")
    void doesNotSaveBookingWithInvalidSeatCode() {
        assertThatThrownBy(() -> service.hold(new HoldSeatsCommand(
                sessionId.value(),
                List.of("A1", "a1")
        ))).isInstanceOf(DomainException.class)
                .hasMessageContaining("Código de assento inválido: a1");

        assertThat(bookings.count()).isZero();
    }
}
