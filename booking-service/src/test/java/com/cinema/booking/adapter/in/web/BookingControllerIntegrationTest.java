package com.cinema.booking.adapter.in.web;

import com.cinema.booking.IntegrationTest;
import com.cinema.booking.application.port.out.BookingRepository;
import com.cinema.booking.application.port.out.SessionRepository;
import com.cinema.booking.domain.model.booking.Booking;
import com.cinema.booking.domain.model.booking.BookingId;
import com.cinema.booking.domain.model.booking.BookingStatus;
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
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class BookingControllerIntegrationTest extends IntegrationTest {

    @Autowired
    private MockMvcTester mvc;
    @Autowired
    private SessionRepository sessions;
    @Autowired
    private BookingRepository bookings;

    private final SessionId sessionId = new SessionId(UUID.randomUUID());

    @BeforeEach
    void saveSession() {
        sessions.save(Session.register(sessionId, Instant.parse("2030-01-10T22:00:00Z"), Money.of("30.00"),
                List.of(new SeatCode("A1"), new SeatCode("A2"), new SeatCode("B1"))));
    }

    @Test
    @DisplayName("POST deve criar a reserva, e o Location deve apontar para ela")
    void holdsSeatsAndExposesBooking() {
        MvcTestResult created = postBooking(body(sessionId.value(), "[\"A1\", \"B1\"]"));
        assertThat(created).hasStatus(HttpStatus.CREATED);

        String location = created.getResponse().getHeader("Location");
        assertThat(mvc.get().uri(location).exchange())
                .hasStatus(HttpStatus.OK)
                .bodyJson().extractingPath("$.status")
                .isEqualTo("HELD");
    }

    @Test
    @DisplayName("POST deve rejeitar assento já reservado")
    void rejectsSeatAlreadyHeld() {
        MvcTestResult created = postBooking(body(sessionId.value(), "[\"A1\", \"A2\"]"));
        assertThat(created).hasStatus(HttpStatus.CREATED);

        assertThat(postBooking(body(sessionId.value(), "[\"A2\", \"B1\"]")))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath("$.detail")
                .isEqualTo("Um ou mais assentos já estão reservados.");
    }

    @Test
    @DisplayName("POST deve rejeitar assento que não está na sessão")
    void rejectsSeatNotInSession() {
        assertThat(postBooking(body(sessionId.value(), "[\"A1\", \"Z9\"]")))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.detail")
                .isEqualTo("Assentos inexistentes na sessão: [Z9]");
    }

    @Test
    @DisplayName("POST deve rejeitar reserva sem assentos")
    void rejectsMissingSeatCodes() {
        String json ="""
                {"sessionId": "%s"}
                """.formatted(sessionId.value());

        assertThat(postBooking(json))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.detail")
                .isEqualTo("Invalid request content.");
    }

    @Test
    @DisplayName("POST deve retornar NOT_FOUND para sessão não encontrada")
    void returnsNotFoundForUnknownSession() {
        UUID unknownSession = UUID.randomUUID();
        assertThat(postBooking(body(unknownSession, "[\"A1\"]")))
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson().extractingPath("$.detail")
                .isEqualTo("Sessão não encontrada: " + unknownSession);
    }

    @Test
    @DisplayName("GET deve retornar NOT_FOUND para reserva não encontrada")
    void returnsNotFoundForUnknownBooking() {
        UUID unknownBooking = UUID.randomUUID();
        assertThat(getBooking(unknownBooking))
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson().extractingPath("$.detail")
                .isEqualTo("Reserva não encontrada: " + unknownBooking);
    }

    @Test
    @DisplayName("DELETE deve cancelar a reserva e liberar os assentos")
    void cancelsBookingAndReleasesSeats() {
        String location = postBooking(body(sessionId.value(), "[\"A1\"]")).getResponse().getHeader("Location");

        assertThat(deleteBooking(location)).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(mvc.get().uri(location).exchange())
                .hasStatus(HttpStatus.OK)
                .bodyJson().extractingPath("$.status")
                .isEqualTo("CANCELLED");
        assertThat(postBooking(body(sessionId.value(), "[\"A1\"]"))).hasStatus(HttpStatus.CREATED);
    }

    @Test
    @DisplayName("DELETE repetido deve devolver NO_CONTENT de novo")
    void cancellingTwiceReturnsNoContent() {
        String location = postBooking(body(sessionId.value(), "[\"A1\"]")).getResponse().getHeader("Location");

        assertThat(deleteBooking(location)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(deleteBooking(location)).hasStatus(HttpStatus.NO_CONTENT);
    }

    @Test
    @DisplayName("DELETE deve retornar CONFLICT para reserva fora de HELD")
    void rejectsCancellingExpiredBooking() {
        Booking expired = Booking.restore(BookingId.generate(), sessionId, List.of(new SeatCode("A1")),
                BookingStatus.EXPIRED, Instant.parse("2030-01-10T21:10:00Z"));
        bookings.save(expired);

        assertThat(deleteBooking("/bookings/" + expired.getId().value()))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath("$.detail")
                .isEqualTo("Só reservas em HELD podem ser canceladas (status atual: EXPIRED)");
    }

    @Test
    @DisplayName("DELETE deve retornar NOT_FOUND para reserva não encontrada")
    void returnsNotFoundWhenCancellingUnknownBooking() {
        UUID unknownBooking = UUID.randomUUID();
        assertThat(deleteBooking("/bookings/" + unknownBooking))
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson().extractingPath("$.detail")
                .isEqualTo("Reserva não encontrada: " + unknownBooking);
    }

    private String body(UUID sessionId, String seatCodesJson) {
        return """
                {"sessionId": "%s", "seatCodes": %s}
                """.formatted(sessionId, seatCodesJson);
    }

    private MvcTestResult postBooking(String json) {
        return mvc.post().uri("/bookings")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .exchange();
    }

    private MvcTestResult getBooking(UUID id) {
        return mvc.get().uri("/bookings/" + id)
                .exchange();
    }

    private MvcTestResult deleteBooking(String uri) {
        return mvc.delete().uri(uri).exchange();
    }
}
