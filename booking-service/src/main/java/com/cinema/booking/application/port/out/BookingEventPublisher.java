package com.cinema.booking.application.port.out;

import com.cinema.booking.domain.model.booking.PaymentRequested;

public interface BookingEventPublisher {
    void publish(PaymentRequested event);
}
