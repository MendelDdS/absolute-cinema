package com.cinema.booking.application.service;

import com.cinema.booking.application.exception.BookingNotFoundException;
import com.cinema.booking.application.port.in.CancelBookingUseCase;
import com.cinema.booking.application.port.out.BookingRepository;
import com.cinema.booking.domain.model.booking.Booking;
import com.cinema.booking.domain.model.booking.BookingId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CancelBookingService implements CancelBookingUseCase {

    private final BookingRepository bookingRepository;

    public CancelBookingService(BookingRepository bookingRepository) {
        this.bookingRepository = bookingRepository;
    }

    @Override
    @Transactional
    public void cancel(BookingId id) {
        Booking booking = bookingRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new BookingNotFoundException(id));
        booking.cancel();

        bookingRepository.save(booking);
    }
}
