package com.cinema.booking.adapter.out.kafka.message;

import com.cinema.booking.domain.model.booking.PaymentRequested;

import java.math.BigDecimal;
import java.util.UUID;

public record PaymentRequestedMessage(UUID bookingId, BigDecimal amount, String occurredAt) {

    public static PaymentRequestedMessage from(PaymentRequested event) {
        return new PaymentRequestedMessage(event.bookingId().value(), event.amount().amount(), event.occurredAt().toString());
    }
}
