package com.cinema.booking.domain.exception;

public class SeatsUnavailableException extends DomainException {
    public SeatsUnavailableException() {
        super("Um ou mais assentos já estão reservados.");
    }
}
