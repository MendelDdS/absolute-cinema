package com.cinema.booking.adapter.out.persistence;

import com.cinema.booking.IntegrationTest;
import com.cinema.booking.application.port.out.BookingRepository;
import com.cinema.booking.application.port.out.SessionRepository;
import com.cinema.booking.domain.exception.SeatsUnavailableException;
import com.cinema.booking.domain.model.booking.Booking;
import com.cinema.booking.domain.model.booking.BookingId;
import com.cinema.booking.domain.model.booking.BookingStatus;
import com.cinema.booking.domain.model.session.SeatCode;
import com.cinema.booking.domain.model.session.Session;
import com.cinema.booking.domain.model.session.SessionId;
import com.cinema.booking.domain.model.shared.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BookingPersistenceAdapterIntegrationTest extends IntegrationTest {

    private static final Instant EXPIRES_AT = Instant.parse("2030-01-10T21:10:00Z");

    @Autowired
    private BookingRepository bookings;
    @Autowired
    private SessionRepository sessions;

    private final SessionId sessionId = new SessionId(UUID.randomUUID());

    @BeforeEach
    void saveSession() {
        sessions.save(Session.register(sessionId, Instant.parse("2030-01-10T22:00:00Z"), Money.of("30.00"),
                List.of(new SeatCode("A1"), new SeatCode("A2"), new SeatCode("B1"))));
    }

    @Test
    @DisplayName("deve salvar e ler a reserva")
    void savesAndReadsBooking() {
        Booking booking = booking(BookingStatus.HELD, "A1", "B1");
        bookings.save(booking);

        Booking found = bookings.findById(booking.getId()).orElseThrow();

        assertThat(found.getSessionId()).isEqualTo(sessionId);
        assertThat(found.getStatus()).isEqualTo(BookingStatus.HELD);
        assertThat(found.getExpiresAt()).isEqualTo(EXPIRES_AT);
        assertThat(found.getSeats()).extracting(SeatCode::value).containsExactlyInAnyOrder("A1", "B1");
    }

    @Test
    @DisplayName("deve rejeitar assento já reservado")
    void rejectsSeatAlreadyHeld() {
        Booking booking = booking(BookingStatus.HELD,   "A1", "A2");
        bookings.save(booking);

        Booking secondBooking = booking(BookingStatus.HELD, "A2", "B1");

        assertThatThrownBy(() -> bookings.save(secondBooking))
                .isInstanceOf(SeatsUnavailableException.class);

        assertThat(bookings.findById(secondBooking.getId())).isEmpty();
    }

    @Test
    @DisplayName("deve reservar assento liberado por inatividade")
    void allowsSeatReleasedByInactiveBooking() {
        Booking booking = booking(BookingStatus.EXPIRED,   "A1");
        bookings.save(booking);

        Booking secondBooking = booking(BookingStatus.HELD, "A1");
        bookings.save(secondBooking);

        assertThat(bookings.findById(secondBooking.getId())).isPresent();
    }

    @Test
    @DisplayName("deve rejeitar reserva de assento fora da sessão")
    void rejectsSeatsOutsideSession() {
        Booking booking = booking(BookingStatus.HELD,   "Z1");

        assertThatThrownBy(() -> bookings.save(booking))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Booking booking(BookingStatus status, String... seats) {
        return Booking.restore(BookingId.generate(), sessionId,
                Arrays.stream(seats).map(SeatCode::new).toList(), status, EXPIRES_AT);
    }
}
