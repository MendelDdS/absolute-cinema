package com.cinema.booking.adapter.out.persistence.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "bookings")
public class BookingJpaEntity {

    @Id
    private UUID id;

    @Column(name = "session_id", nullable = false)
    private UUID sessionId;

    @Column(name = "status", nullable = false)
    private String status;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @ElementCollection
    @CollectionTable(name = "booking_seats", joinColumns = @JoinColumn(name = "booking_id"))
    private List<BookingSeatJpaEmbeddable> seats = new ArrayList<>();

    protected BookingJpaEntity() {}

    public BookingJpaEntity(UUID id, UUID sessionId, String status, Instant expiresAt,
                            List<BookingSeatJpaEmbeddable> seats) {
        this.id = id;
        this.sessionId = sessionId;
        this.status = status;
        this.expiresAt = expiresAt;
        this.seats = seats;
    }

    public UUID getId() {
        return id;
    }

    public UUID getSessionId() {
        return sessionId;
    }

    public String getStatus() {
        return status;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public List<BookingSeatJpaEmbeddable> getSeats() {
        return seats;
    }
}
