package com.cinema.booking.domain.model.booking;

import com.cinema.booking.domain.model.shared.Money;

import java.time.Instant;

public record PaymentRequested(BookingId bookingId, Money amount, Instant occurredAt) {
}
