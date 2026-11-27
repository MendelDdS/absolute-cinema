package com.cinema.booking.application.service;

import com.cinema.booking.application.exception.SessionNotFoundException;
import com.cinema.booking.application.port.in.SeatMapQueryUseCase;
import com.cinema.booking.application.port.out.query.SeatMapQueryRepository;
import com.cinema.booking.application.query.SeatView;
import com.cinema.booking.domain.model.session.SessionId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class SeatMapQueryService implements SeatMapQueryUseCase {

    private final SeatMapQueryRepository repository;

    public SeatMapQueryService(SeatMapQueryRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<SeatView> get(SessionId sessionId) {
        List<SeatView> seats = repository.findBySessionId(sessionId);
        // Toda sessão tem ao menos um assento (invariante do Session), então lista vazia = sessão inexistente.
        if (seats.isEmpty()) {
            throw new SessionNotFoundException(sessionId);
        }
        return seats;
    }
}
