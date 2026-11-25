package com.cinema.booking.application.fake;

import com.cinema.booking.application.port.out.BookingRepository;
import com.cinema.booking.domain.model.booking.Booking;
import com.cinema.booking.domain.model.booking.BookingId;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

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

    public int count() {
        return store.size();
    }
}
