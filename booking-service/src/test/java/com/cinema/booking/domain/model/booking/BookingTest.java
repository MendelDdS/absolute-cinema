package com.cinema.booking.domain.model.booking;

import com.cinema.booking.domain.exception.DomainException;
import com.cinema.booking.domain.model.session.SeatCode;
import com.cinema.booking.domain.model.session.Session;
import com.cinema.booking.domain.model.session.SessionId;
import com.cinema.booking.domain.model.shared.Money;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

class BookingTest {
    private static final Instant STARTS_AT = Instant.parse("2030-01-10T22:00:00Z");
    private static final Clock ONE_HOUR_BEFORE = Clock.fixed(Instant.parse("2030-01-10T21:00:00Z"), ZoneOffset.UTC);
    private static final Duration HOLD = Duration.ofMinutes(10);

    private final Session session = Session.register(
            new SessionId(UUID.randomUUID()), STARTS_AT, Money.of("30.00"),
            List.of(new SeatCode("A1"), new SeatCode("A2"), new SeatCode("B1")));

    @Test
    @DisplayName("deve reservar assentos com prazo de expiração")
    void holdsSeatsUntilExpiration() {
        Booking booking = Booking.hold(session, List.of(new SeatCode("A1"), new SeatCode("B1")), HOLD, ONE_HOUR_BEFORE);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.HELD);
        assertThat(booking.getSessionId()).isEqualTo(session.getId());
        assertThat(booking.getSeats()).extracting(SeatCode::value).containsExactlyInAnyOrder("A1", "B1");
        assertThat(booking.getExpiresAt()).isEqualTo(Instant.parse("2030-01-10T21:10:00Z"));
    }

    @Test
    @DisplayName("deve rejeitar reserva sem assentos")
    void rejectsBookingWithoutSeats() {
        assertThatThrownBy(() -> Booking.hold(session, List.of(), HOLD, ONE_HOUR_BEFORE))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("ao menos um");
    }

    @Test
    @DisplayName("deve rejeitar reserva com assentos duplicados")
    void rejectsDuplicateSeats() {
        assertThatThrownBy(() -> Booking.hold(session, List.of(new SeatCode("A1"), new SeatCode("A1")), HOLD, ONE_HOUR_BEFORE))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("repetidos");
    }

    @Test
    @DisplayName("deve rejeitar reserva com assentos fora da sessão")
    void rejectsSeatNotInSession() {
        assertThatThrownBy(() -> Booking.hold(session, List.of(new SeatCode("A1"), new SeatCode("Z9")), HOLD, ONE_HOUR_BEFORE))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("Z9");
    }

    @Test
    @DisplayName("deve rejeitar reserva de uma sessão já iniciada")
    void rejectsSessionAlreadyStarted() {
        assertThatThrownBy(() -> Booking.hold(session, List.of(new SeatCode("A1")), HOLD, Clock.fixed(STARTS_AT, ZoneOffset.UTC)))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("já começou");
    }
}
