package com.cinema.booking.application.port.in;

import com.cinema.booking.domain.model.booking.BookingId;

public interface RequestPaymentUseCase {
    void requestPayment(BookingId id);
}
