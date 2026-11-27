package com.cinema.booking.domain.model.booking;

import com.cinema.booking.domain.exception.DomainException;
import com.cinema.booking.domain.exception.InvalidBookingStateException;
import com.cinema.booking.domain.model.session.SeatCode;
import com.cinema.booking.domain.model.session.Session;
import com.cinema.booking.domain.model.session.SessionId;
import com.cinema.booking.domain.model.shared.Money;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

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

    @Test
    @DisplayName("deve expirar a reserva no instante exato do prazo")
    void expiresHeldBookingAtDeadline() {
        Booking booking = Booking.hold(session, List.of(new SeatCode("A1")), HOLD, ONE_HOUR_BEFORE);

        booking.expire(Clock.fixed(Instant.parse("2030-01-10T21:10:00Z"), ZoneOffset.UTC));

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.EXPIRED);
    }

    @Test
    @DisplayName("deve rejeitar a expiração antes do prazo")
    void rejectsExpiringBeforeDeadline() {
        Booking booking = Booking.hold(session, List.of(new SeatCode("A1")), HOLD, ONE_HOUR_BEFORE);

        assertThatThrownBy(() -> booking.expire(Clock.fixed(Instant.parse("2030-01-10T21:09:59Z"), ZoneOffset.UTC)))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("não venceu");
    }

    @Test
    @DisplayName("deve rejeitar a expiração de reserva que não está em HELD")
    void rejectsExpiringBookingNotHeld() {
        Booking booking = Booking.restore(BookingId.generate(), session.getId(), List.of(new SeatCode("A1")),
                BookingStatus.CONFIRMED, Instant.parse("2030-01-10T21:10:00Z"));

        assertThatThrownBy(() -> booking.expire(Clock.fixed(Instant.parse("2030-01-10T21:10:00Z"), ZoneOffset.UTC)))
                .isInstanceOf(InvalidBookingStateException.class)
                .hasMessageContaining("CONFIRMED");
    }

    @Test
    @DisplayName("deve cancelar reserva em HELD")
    void cancelsHeldBooking() {
        Booking booking = Booking.hold(session, List.of(new SeatCode("A1")), HOLD, ONE_HOUR_BEFORE);

        booking.cancel();

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
    }

    @Test
    @DisplayName("deve ignorar o cancelamento da reserva já cancelada")
    void cancellingCancelledBookingDoesNothing() {
        Booking booking = restored(BookingStatus.CANCELLED);

        booking.cancel();

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = {"PAYMENT_PENDING", "CONFIRMED", "EXPIRED"})
    @DisplayName("deve rejeitar o cancelamento de reserva fora de HELD")
    void rejectsCancellingBookingNotHeld(BookingStatus status) {
        Booking booking = restored(status);

        assertThatThrownBy(booking::cancel)
                .isInstanceOf(InvalidBookingStateException.class)
                .hasMessageContaining(status.name());
    }

    private Booking restored(BookingStatus status) {
        return Booking.restore(BookingId.generate(), session.getId(), List.of(new SeatCode("A1")),
                status, Instant.parse("2030-01-10T21:10:00Z"));
    }
}
