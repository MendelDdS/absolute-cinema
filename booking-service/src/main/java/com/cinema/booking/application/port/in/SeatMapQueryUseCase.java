package com.cinema.booking.application.port.in;

import com.cinema.booking.application.query.SeatView;
import com.cinema.booking.domain.model.session.SessionId;

import java.util.List;

public interface SeatMapQueryUseCase {
    List<SeatView> get(SessionId sessionId);
}
