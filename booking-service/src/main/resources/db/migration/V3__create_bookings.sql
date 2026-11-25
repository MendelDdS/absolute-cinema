CREATE TABLE bookings (
    id          UUID         PRIMARY KEY,
    session_id  UUID         NOT NULL REFERENCES sessions (id),
    status      VARCHAR(20)  NOT NULL
                CHECK (status IN ('HELD', 'PAYMENT_PENDING', 'CONFIRMED', 'EXPIRED', 'CANCELLED')),
    expires_at  TIMESTAMPTZ  NOT NULL
);

CREATE TABLE booking_seats (
    booking_id  UUID         NOT NULL REFERENCES bookings (id) ON DELETE CASCADE,
    session_id  UUID         NOT NULL,
    seat_code   VARCHAR(10)  NOT NULL,
    active      BOOLEAN      NOT NULL,
    PRIMARY KEY (booking_id, seat_code),
    FOREIGN KEY (session_id, seat_code) REFERENCES session_seats (session_id, seat_code)
);

CREATE UNIQUE INDEX booking_seats_active_uq
    ON booking_seats (session_id, seat_code)
    WHERE active;
