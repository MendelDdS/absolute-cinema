package com.cinema.booking.domain.exception;

public class InvalidBookingStateException extends DomainException {
    public InvalidBookingStateException(String message) {
        super(message);
    }
}
