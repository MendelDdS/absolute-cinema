package com.cinema.booking.adapter.in.web;

import com.cinema.booking.IntegrationTest;
import com.cinema.booking.application.port.out.SessionRepository;
import com.cinema.booking.domain.model.session.SeatCode;
import com.cinema.booking.domain.model.session.Session;
import com.cinema.booking.domain.model.session.SessionId;
import com.cinema.booking.domain.model.shared.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import java.time.Instant;
import java.util.List;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SessionControllerIntegrationTest extends IntegrationTest {

    @Autowired
    private MockMvcTester mvc;
    @Autowired
    private SessionRepository sessions;

    private final SessionId sessionId = new SessionId(UUID.randomUUID());

    @BeforeEach
    void saveSession() {
        sessions.save(Session.register(sessionId, Instant.parse("2030-01-10T22:00:00Z"), Money.of("30.00"),
                List.of(new SeatCode("B1"), new SeatCode("A1"), new SeatCode("A2"))));
    }

    @Test
    @DisplayName("GET deve devolver o mapa na ordem da sala, com o assento reservado ocupado")
    void returnsSeatMapWithHeldSeatOccupied() {
        assertThat(mvc.post().uri("/bookings")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"sessionId": "%s", "seatCodes": ["A1"]}
                        """.formatted(sessionId.value()))
                .exchange())
                .hasStatus(HttpStatus.CREATED);

        assertThat(mvc.get().uri("/sessions/{id}/seats", sessionId.value()).exchange())
                .hasStatus(HttpStatus.OK)
                .bodyJson().isStrictlyEqualTo("""
                        [
                          {"code": "B1", "status": "AVAILABLE"},
                          {"code": "A1", "status": "OCCUPIED"},
                          {"code": "A2", "status": "AVAILABLE"}
                        ]
                        """);
    }

    @Test
    @DisplayName("GET deve retornar NOT_FOUND para sessão inexistente")
    void returnsNotFoundForUnknownSession() {
        UUID unknownSession = UUID.randomUUID();

        assertThat(mvc.get().uri("/sessions/{id}/seats", unknownSession).exchange())
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson().extractingPath("$.detail")
                .isEqualTo("Sessão não encontrada: " + unknownSession);
    }
}
