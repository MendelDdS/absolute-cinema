package com.cinema.booking.application.service;

import com.cinema.booking.IntegrationTest;
import com.cinema.booking.application.port.in.ExpireHoldsUseCase;
import com.cinema.booking.application.port.in.SeatMapQueryUseCase;
import com.cinema.booking.application.port.out.BookingRepository;
import com.cinema.booking.application.port.out.SessionRepository;
import com.cinema.booking.application.query.SeatStatus;
import com.cinema.booking.application.query.SeatView;
import com.cinema.booking.domain.model.booking.Booking;
import com.cinema.booking.domain.model.booking.BookingId;
import com.cinema.booking.domain.model.booking.BookingStatus;
import com.cinema.booking.domain.model.session.SeatCode;
import com.cinema.booking.domain.model.session.Session;
import com.cinema.booking.domain.model.session.SessionId;
import com.cinema.booking.domain.model.shared.Money;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ExpireHoldsServiceIntegrationTest extends IntegrationTest {

    @Autowired
    private ExpireHoldsUseCase expireHolds;
    @Autowired
    private SeatMapQueryUseCase seatMap;
    @Autowired
    private SessionRepository sessions;
    @Autowired
    private BookingRepository bookings;

    @Test
    @DisplayName("deve expirar o hold vencido e liberar o assento no mapa")
    void expiresDueHoldAndReleasesSeat() {
        SessionId sessionId = new SessionId(UUID.randomUUID());
        sessions.save(Session.register(sessionId, Instant.parse("2030-01-10T22:00:00Z"), Money.of("30.00"),
                List.of(new SeatCode("A1"))));
        bookings.save(Booking.restore(BookingId.generate(), sessionId, List.of(new SeatCode("A1")),
                BookingStatus.HELD, Instant.parse("2020-01-01T00:00:00Z")));

        assertThat(expireHolds.expireHolds()).isEqualTo(1);
        assertThat(seatMap.get(sessionId)).containsExactly(new SeatView("A1", SeatStatus.AVAILABLE));
    }
}
