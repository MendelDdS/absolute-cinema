package com.cinema.booking.application.fake;

import com.cinema.booking.application.port.out.BookingRepository;
import com.cinema.booking.domain.model.booking.Booking;
import com.cinema.booking.domain.model.booking.BookingId;
import com.cinema.booking.domain.model.booking.BookingStatus;

import java.time.Instant;
import java.util.*;

public class InMemoryBookingRepository implements BookingRepository {
    private final Map<BookingId, Booking> store = new HashMap<>();

    @Override
    public void save(Booking booking) {
        store.put(booking.getId(), booking);
    }

    @Override
    public Optional<Booking> findById(BookingId id) {
        return Optional.ofNullable(store.get(id));
    }

    @Override
    public List<Booking> findExpiredHolds(Instant now, int limit) {
        return store.values().stream()
                .filter(booking -> booking.getStatus() == BookingStatus.HELD)
                .filter(booking -> !booking.getExpiresAt().isAfter(now))
                .sorted(Comparator.comparing(Booking::getExpiresAt))
                .limit(limit)
                .toList();
    }

    public int count() {
        return store.size();
    }
}
