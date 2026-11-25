package com.cinema.booking.domain.model.booking;

public enum BookingStatus {
    HELD, PAYMENT_PENDING, CONFIRMED, EXPIRED, CANCELLED;

    public boolean occupiesSeats() {
        return switch (this) {
            case HELD, PAYMENT_PENDING, CONFIRMED -> true;
            case EXPIRED, CANCELLED -> false;
        };
    }
}
