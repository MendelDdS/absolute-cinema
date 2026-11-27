package com.cinema.booking.adapter.out.persistence;

import com.cinema.booking.IntegrationTest;
import com.cinema.booking.application.port.out.BookingRepository;
import com.cinema.booking.application.port.out.SessionRepository;
import com.cinema.booking.application.port.out.query.SeatMapQueryRepository;
import com.cinema.booking.application.query.SeatView;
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

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static com.cinema.booking.application.query.SeatStatus.AVAILABLE;
import static com.cinema.booking.application.query.SeatStatus.OCCUPIED;
import static org.assertj.core.api.Assertions.assertThat;

class SeatMapQueryPersistenceAdapterIntegrationTest extends IntegrationTest {

    private static final Instant EXPIRES_AT = Instant.parse("2030-01-10T21:10:00Z");

    @Autowired
    private SeatMapQueryRepository seatMap;
    @Autowired
    private SessionRepository sessions;
    @Autowired
    private BookingRepository bookings;

    private final SessionId sessionId = new SessionId(UUID.randomUUID());

    @BeforeEach
    void saveSession() {
        sessions.save(Session.register(sessionId, Instant.parse("2030-01-10T22:00:00Z"), Money.of("30.00"),
                List.of(new SeatCode("B1"), new SeatCode("A1"), new SeatCode("A2"))));
    }

    @Test
    @DisplayName("deve devolver todos os assentos livres, na ordem da sala")
    void returnsAllSeatsAvailableInRoomOrder() {
        assertThat(seatMap.findBySessionId(sessionId)).containsExactly(
                new SeatView("B1", AVAILABLE),
                new SeatView("A1", AVAILABLE),
                new SeatView("A2", AVAILABLE));
    }

    @Test
    @DisplayName("deve marcar como ocupados os assentos de reservas ativas")
    void marksSeatsOfActiveBookingsAsOccupied() {
        bookings.save(booking(BookingStatus.HELD, "A1"));

        assertThat(seatMap.findBySessionId(sessionId)).containsExactly(
                new SeatView("B1", AVAILABLE),
                new SeatView("A1", OCCUPIED),
                new SeatView("A2", AVAILABLE));
    }

    @Test
    @DisplayName("deve ignorar reservas inativas, sem repetir o assento")
    void ignoresInactiveBookings() {
        bookings.save(booking(BookingStatus.EXPIRED, "A1"));
        bookings.save(booking(BookingStatus.EXPIRED, "A2"));
        bookings.save(booking(BookingStatus.HELD, "A2"));

        assertThat(seatMap.findBySessionId(sessionId)).containsExactly(
                new SeatView("B1", AVAILABLE),
                new SeatView("A1", AVAILABLE),
                new SeatView("A2", OCCUPIED));
    }

    @Test
    @DisplayName("deve devolver lista vazia para sessão inexistente")
    void returnsEmptyForUnknownSession() {
        assertThat(seatMap.findBySessionId(new SessionId(UUID.randomUUID()))).isEmpty();
    }

    private Booking booking(BookingStatus status, String... seats) {
        return Booking.restore(BookingId.generate(), sessionId,
                Arrays.stream(seats).map(SeatCode::new).toList(), status, EXPIRES_AT);
    }
}
