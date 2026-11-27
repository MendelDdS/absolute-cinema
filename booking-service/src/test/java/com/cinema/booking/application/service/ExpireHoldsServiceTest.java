package com.cinema.booking.application.service;

import com.cinema.booking.application.fake.InMemoryBookingRepository;
import com.cinema.booking.domain.model.booking.Booking;
import com.cinema.booking.domain.model.booking.BookingId;
import com.cinema.booking.domain.model.booking.BookingStatus;
import com.cinema.booking.domain.model.session.SeatCode;
import com.cinema.booking.domain.model.session.SessionId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ExpireHoldsServiceTest {

    private static final Instant NOW = Instant.parse("2030-01-10T21:00:00Z");

    private final InMemoryBookingRepository bookings = new InMemoryBookingRepository();
    private final ExpireHoldsService service = new ExpireHoldsService(bookings, Clock.fixed(NOW, ZoneOffset.UTC));

    private final SessionId sessionId = new SessionId(UUID.randomUUID());

    @Test
    @DisplayName("deve expirar e salvar os holds vencidos, devolvendo quantos expirou")
    void expiresAndSavesDueHolds() {
        Booking due = held(NOW.minusSeconds(60));
        Booking notDue = held(NOW.plusSeconds(60));
        bookings.save(due);
        bookings.save(notDue);

        int expired = service.expireHolds();

        assertThat(expired).isEqualTo(1);
        assertThat(bookings.findById(due.getId()).orElseThrow().getStatus()).isEqualTo(BookingStatus.EXPIRED);
        assertThat(bookings.findById(notDue.getId()).orElseThrow().getStatus()).isEqualTo(BookingStatus.HELD);
    }

    private Booking held(Instant expiresAt) {
        return Booking.restore(BookingId.generate(), sessionId, List.of(new SeatCode("A1")),
                BookingStatus.HELD, expiresAt);
    }
}
