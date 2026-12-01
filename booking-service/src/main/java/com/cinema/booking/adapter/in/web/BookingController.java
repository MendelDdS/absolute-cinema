package com.cinema.booking.adapter.in.web;

import com.cinema.booking.application.port.in.BookingQueryUseCase;
import com.cinema.booking.application.port.in.CancelBookingUseCase;
import com.cinema.booking.application.port.in.HoldSeatsUseCase;
import com.cinema.booking.application.query.BookingView;
import com.cinema.booking.domain.model.booking.BookingId;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/bookings")
class BookingController {

    private final HoldSeatsUseCase holdSeatsUseCase;
    private final BookingQueryUseCase queryBooking;
    private final CancelBookingUseCase cancelBooking;

    public BookingController(HoldSeatsUseCase holdSeatsUseCase, BookingQueryUseCase queryBooking, CancelBookingUseCase cancelBooking) {
        this.holdSeatsUseCase = holdSeatsUseCase;
        this.queryBooking = queryBooking;
        this.cancelBooking = cancelBooking;
    }

    @PostMapping
    ResponseEntity<Void> hold(@Valid @RequestBody HoldSeatsRequest request) {
        BookingId id = holdSeatsUseCase.hold(request.toCommand());
        return ResponseEntity.created(URI.create("/bookings/" + id.value())).build();
    }

    @GetMapping("/{id}")
    BookingView get(@PathVariable UUID id) {
        return queryBooking.get(new BookingId(id));
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> cancel(@PathVariable UUID id) {
        cancelBooking.cancel(new BookingId(id));
        return ResponseEntity.noContent().build();
    }
}
