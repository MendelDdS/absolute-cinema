package com.cinema.booking.application.service;

import com.cinema.booking.application.exception.BookingNotFoundException;
import com.cinema.booking.application.port.in.BookingQueryUseCase;
import com.cinema.booking.application.port.out.BookingRepository;
import com.cinema.booking.application.query.BookingView;
import com.cinema.booking.domain.model.booking.BookingId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class BookingQueryService implements BookingQueryUseCase {

    private final BookingRepository repository;

    public BookingQueryService(BookingRepository repository) {
        this.repository = repository;
    }

    @Override
    public BookingView get(BookingId id) {
        return repository.findById(id)
                .map(BookingView::from)
                .orElseThrow(() -> new BookingNotFoundException(id));
    }
}
