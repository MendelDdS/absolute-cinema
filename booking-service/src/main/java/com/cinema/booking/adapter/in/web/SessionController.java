package com.cinema.booking.adapter.in.web;

import com.cinema.booking.application.port.in.SeatMapQueryUseCase;
import com.cinema.booking.application.query.SeatView;
import com.cinema.booking.domain.model.session.SessionId;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/sessions")
class SessionController {

    private final SeatMapQueryUseCase seatMapQuery;

    public SessionController(SeatMapQueryUseCase seatMapQuery) {
        this.seatMapQuery = seatMapQuery;
    }

    @GetMapping("/{id}/seats")
    List<SeatView> getSeats(@PathVariable UUID id) {
        return seatMapQuery.get(new SessionId(id));
    }
}
