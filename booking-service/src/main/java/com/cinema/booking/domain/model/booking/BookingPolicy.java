package com.cinema.booking.domain.model.booking;

import com.cinema.booking.domain.exception.DomainException;

import java.time.Duration;
import java.util.Objects;

public record BookingPolicy(Duration holdDuration) {
    public BookingPolicy {
        Objects.requireNonNull(holdDuration, "Prazo da reserva não pode ser nulo");
        if (!holdDuration.isPositive()) {
            throw new DomainException("O prazo da reserva deve ser positivo");
        }
    }
}
