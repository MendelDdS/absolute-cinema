package com.cinema.booking.application.port.out.query;

import com.cinema.booking.application.query.SeatView;
import com.cinema.booking.domain.model.session.SessionId;

import java.util.List;

public interface SeatMapQueryRepository {
    List<SeatView> findBySessionId(SessionId sessionId);
}
