package com.cinema.booking.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.util.UUID;

@Embeddable
public class BookingSeatJpaEmbeddable {

    @Column(name = "session_id", nullable = false)
    private UUID sessionId;

    @Column(name = "seat_code", nullable = false)
    private String seatCode;

    @Column(name = "active", nullable = false)
    private boolean active;

    protected BookingSeatJpaEmbeddable() {}

    public BookingSeatJpaEmbeddable(UUID sessionId, String seatCode, boolean active) {
        this.sessionId = sessionId;
        this.seatCode = seatCode;
        this.active = active;
    }

    public UUID getSessionId() {
        return sessionId;
    }

    public String getSeatCode() {
        return seatCode;
    }

    public boolean isActive() {
        return active;
    }
}
