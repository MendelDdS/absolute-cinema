package com.cinema.booking.application.service;

import com.cinema.booking.application.exception.SessionNotFoundException;
import com.cinema.booking.application.fake.InMemorySeatMapQueryRepository;
import com.cinema.booking.application.query.SeatStatus;
import com.cinema.booking.application.query.SeatView;
import com.cinema.booking.domain.model.session.SessionId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SeatMapQueryServiceTest {

    private final InMemorySeatMapQueryRepository repository = new InMemorySeatMapQueryRepository();
    private final SeatMapQueryService service = new SeatMapQueryService(repository);

    private final SessionId sessionId = new SessionId(UUID.randomUUID());

    @Test
    @DisplayName("deve devolver os assentos na ordem em que o repositório os entrega")
    void returnsSeatsInRepositoryOrder() {
        List<SeatView> seats = List.of(
                new SeatView("B1", SeatStatus.OCCUPIED),
                new SeatView("A1", SeatStatus.AVAILABLE));
        repository.put(sessionId, seats);

        assertThat(service.get(sessionId)).containsExactlyElementsOf(seats);
    }

    @Test
    @DisplayName("deve lançar SessionNotFoundException quando a sessão não existe")
    void failsWhenSessionNotFound() {
        assertThatThrownBy(() -> service.get(sessionId))
                .isInstanceOf(SessionNotFoundException.class)
                .hasMessageContaining(sessionId.value().toString());
    }
}
