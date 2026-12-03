package com.cinema.booking.application.fake;

import com.cinema.booking.application.port.out.BookingEventPublisher;
import com.cinema.booking.domain.model.booking.PaymentRequested;

import java.util.ArrayList;
import java.util.List;

public class RecordingBookingEventPublisher implements BookingEventPublisher {

    private final List<PaymentRequested> published = new ArrayList<>();

    @Override
    public void publish(PaymentRequested event) {
        published.add(event);
    }

    public List<PaymentRequested> published() {
        return published;
    }
}
