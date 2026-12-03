package com.cinema.booking.application.service;

import com.cinema.booking.application.exception.BookingNotFoundException;
import com.cinema.booking.application.fake.InMemoryBookingRepository;
import com.cinema.booking.application.fake.InMemorySessionRepository;
import com.cinema.booking.application.fake.RecordingBookingEventPublisher;
import com.cinema.booking.domain.exception.InvalidBookingStateException;
import com.cinema.booking.domain.model.booking.Booking;
import com.cinema.booking.domain.model.booking.BookingId;
import com.cinema.booking.domain.model.booking.BookingStatus;
import com.cinema.booking.domain.model.booking.PaymentRequested;
import com.cinema.booking.domain.model.session.SeatCode;
import com.cinema.booking.domain.model.session.Session;
import com.cinema.booking.domain.model.session.SessionId;
import com.cinema.booking.domain.model.shared.Money;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequestPaymentServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2030-01-10T21:05:00Z"), ZoneOffset.UTC);

    private final InMemorySessionRepository sessions = new InMemorySessionRepository();
    private final InMemoryBookingRepository bookings = new InMemoryBookingRepository();
    private final RecordingBookingEventPublisher publisher = new RecordingBookingEventPublisher();
    private final RequestPaymentService service = new RequestPaymentService(bookings, sessions, publisher, CLOCK);

    private final Session session = Session.restore(new SessionId(UUID.randomUUID()),
            Instant.parse("2030-01-10T22:00:00Z"), Money.of("30.00"),
            List.of(new SeatCode("A1"), new SeatCode("A2")));

    @Test
    @DisplayName("deve requisitar e publicar o pagamento do evento")
    void requestsPaymentAndPublishesEvent() {
        sessions.save(session);

        Booking booking = savedBooking(BookingStatus.HELD);
        service.requestPayment(booking.getId());

        assertThat(bookings.findById(booking.getId()).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.PAYMENT_PENDING);

        assertThat(publisher.published())
                .isEqualTo(List.of(new PaymentRequested(booking.getId(), Money.of("60.00"),
                        Instant.parse("2030-01-10T21:05:00Z"))));
    }

    @Test
    @DisplayName("deve falhar quando a reserva não for encontrada")
    void failsWhenBookingNotFound() {
        BookingId bookingId = BookingId.generate();

        assertThatThrownBy(() -> service.requestPayment(bookingId))
                .isInstanceOf(BookingNotFoundException.class)
                .hasMessageContaining(bookingId.value().toString());
    }

    @Test
    @DisplayName("deve falhar sem publicar quando a reserva não estiver em HELD")
    void failsWithoutPublishingWhenBookingIsNotHeld() {
        sessions.save(session);

        Booking booking = savedBooking(BookingStatus.CANCELLED);

        assertThatThrownBy(() -> service.requestPayment(booking.getId()))
                .isInstanceOf(InvalidBookingStateException.class)
                .hasMessageContaining(BookingStatus.CANCELLED.name());

        assertThat(publisher.published()).isEmpty();
    }

    @Test
    @DisplayName("deve falhar quando a sessão não for encontrada")
    void failsWhenSessionNotFound() {
        Booking booking = savedBooking(BookingStatus.HELD);

        assertThatThrownBy(() -> service.requestPayment(booking.getId()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Sessão da reserva não encontrada");
    }

    private Booking savedBooking(BookingStatus status) {
        Booking booking = Booking.restore(BookingId.generate(), session.getId(),
                List.of(new SeatCode("A1"), new SeatCode("A2")), status, Instant.parse("2030-01-10T21:10:00Z"));
        bookings.save(booking);
        return booking;
    }
}
