package com.cinema.booking.application.exception;

import com.cinema.booking.domain.model.booking.BookingId;

public class BookingNotFoundException extends NotFoundException {
    public BookingNotFoundException(BookingId id) {
        super("Reserva não encontrada: " + id.value());
    }
}
