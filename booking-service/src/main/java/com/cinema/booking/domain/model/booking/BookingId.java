package com.cinema.booking.domain.model.booking;

import java.util.Objects;
import java.util.UUID;

public record BookingId(UUID value) {
    public BookingId {
        Objects.requireNonNull(value, "BookingId não pode ser nulo");
    }

    public static BookingId generate() {
        return new BookingId(UUID.randomUUID());
    }
}
