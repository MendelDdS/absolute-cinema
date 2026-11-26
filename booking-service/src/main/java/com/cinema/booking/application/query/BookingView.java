package com.cinema.booking.application.query;

import com.cinema.booking.domain.model.booking.Booking;
import com.cinema.booking.domain.model.session.SeatCode;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record BookingView(UUID id, UUID sessionId, List<String> seatCodes, String status, Instant expiresAt) {

    public static BookingView from(Booking booking) {
        return new BookingView(
                booking.getId().value(),
                booking.getSessionId().value(),
                booking.getSeats().stream().map(SeatCode::value).toList(),
                booking.getStatus().name(),
                booking.getExpiresAt());
    }
}
