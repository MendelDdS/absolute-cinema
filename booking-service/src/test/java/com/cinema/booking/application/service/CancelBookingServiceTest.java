package com.cinema.booking.application.service;

import com.cinema.booking.application.exception.BookingNotFoundException;
import com.cinema.booking.application.fake.InMemoryBookingRepository;
import com.cinema.booking.domain.model.booking.Booking;
import com.cinema.booking.domain.model.booking.BookingId;
import com.cinema.booking.domain.model.booking.BookingStatus;
import com.cinema.booking.domain.model.session.SeatCode;
import com.cinema.booking.domain.model.session.SessionId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CancelBookingServiceTest {

    private final InMemoryBookingRepository bookings = new InMemoryBookingRepository();
    private final CancelBookingService service = new CancelBookingService(bookings);

    @Test
    @DisplayName("deve cancelar e salvar a reserva")
    void cancelsAndSavesBooking() {
        Booking booking = Booking.restore(BookingId.generate(), new SessionId(UUID.randomUUID()),
                List.of(new SeatCode("A1")), BookingStatus.HELD, Instant.parse("2030-01-10T21:10:00Z"));
        bookings.save(booking);

        service.cancel(booking.getId());

        assertThat(bookings.findById(booking.getId()).orElseThrow().getStatus()).isEqualTo(BookingStatus.CANCELLED);
    }

    @Test
    @DisplayName("deve falhar quando a reserva não existe")
    void failsWhenBookingNotFound() {
        BookingId unknown = BookingId.generate();

        assertThatThrownBy(() -> service.cancel(unknown))
                .isInstanceOf(BookingNotFoundException.class)
                .hasMessageContaining(unknown.value().toString());
    }
}
