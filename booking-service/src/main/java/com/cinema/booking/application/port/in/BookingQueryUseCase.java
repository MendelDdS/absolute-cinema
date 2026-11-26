package com.cinema.booking.application.port.in;

import com.cinema.booking.application.query.BookingView;
import com.cinema.booking.domain.model.booking.BookingId;

public interface BookingQueryUseCase {
    BookingView get(BookingId id);
}
