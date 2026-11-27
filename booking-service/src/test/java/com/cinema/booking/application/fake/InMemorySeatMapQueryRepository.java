package com.cinema.booking.application.fake;

import com.cinema.booking.application.port.out.query.SeatMapQueryRepository;
import com.cinema.booking.application.query.SeatView;
import com.cinema.booking.domain.model.session.SessionId;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class InMemorySeatMapQueryRepository implements SeatMapQueryRepository {

    private final Map<SessionId, List<SeatView>> seatsBySession = new HashMap<>();

    public void put(SessionId sessionId, List<SeatView> seats) {
        seatsBySession.put(sessionId, List.copyOf(seats));
    }

    @Override
    public List<SeatView> findBySessionId(SessionId sessionId) {
        return seatsBySession.getOrDefault(sessionId, List.of());
    }
}
