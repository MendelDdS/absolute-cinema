package com.cinema.booking.application.port.in;

import com.cinema.booking.domain.model.booking.BookingId;

public interface HoldSeatsUseCase {
    BookingId hold(HoldSeatsCommand command);
}
