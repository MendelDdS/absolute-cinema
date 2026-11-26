package com.cinema.booking.application.service;
import com.cinema.booking.IntegrationTest;
import com.cinema.booking.application.port.in.HoldSeatsCommand;
import com.cinema.booking.application.port.in.HoldSeatsUseCase;
import com.cinema.booking.application.port.out.SessionRepository;
import com.cinema.booking.domain.exception.SeatsUnavailableException;
import com.cinema.booking.domain.model.booking.BookingId;
import com.cinema.booking.domain.model.session.SeatCode;
import com.cinema.booking.domain.model.session.Session;
import com.cinema.booking.domain.model.session.SessionId;
import com.cinema.booking.domain.model.shared.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

class HoldSeatsConcurrencyIntegrationTest extends IntegrationTest {

    @Autowired
    private HoldSeatsUseCase holdSeats;
    @Autowired
    private SessionRepository sessions;

    private final SessionId sessionId = new SessionId(UUID.randomUUID());

    @BeforeEach
    void saveSession() {
        sessions.save(Session.register(sessionId, Instant.parse("2030-01-10T22:00:00Z"), Money.of("30.00"),
                List.of(new SeatCode("A1"), new SeatCode("A2"), new SeatCode("B1"))));
    }

    @Test
    @DisplayName("só uma de várias reservas simultâneas do mesmo assento deve ser aceita")
    void onlyOneConcurrentHoldWinsTheSameSeat() {
        int attempts = 5;
        List<Future<BookingId>> results = holdConcurrently(Collections.nCopies(attempts, List.of("A1")));

        assertThat(failures(results))
                .hasSize(attempts - 1)
                .hasOnlyElementsOfType(SeatsUnavailableException.class);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM bookings", Integer.class))
                .isEqualTo(1);
    }

    @RepeatedTest(20)
    @DisplayName("só uma de duas reservas simultâneas com os mesmos assentos em ordem cruzada deve ser aceita")
    void onlyOneConcurrentHoldWinsWithCrossedSeatOrder() {
        List<Future<BookingId>> results = holdConcurrently(List.of(
                List.of("A1", "A2"),
                List.of("A2", "A1")));

        assertThat(failures(results))
                .hasSize(1)
                .hasOnlyElementsOfType(SeatsUnavailableException.class);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM bookings", Integer.class))
                .isEqualTo(1);
    }

    private List<Future<BookingId>> holdConcurrently(List<List<String>> seatsPerAttempt) {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<BookingId>> results = new ArrayList<>();

        try (ExecutorService executor = Executors.newFixedThreadPool(seatsPerAttempt.size())) {
            for (List<String> seats : seatsPerAttempt) {
                results.add(executor.submit(() -> {
                    start.await();
                    return holdSeats.hold(new HoldSeatsCommand(sessionId.value(), seats));
                }));
            }
            start.countDown();
        }
        return results;
    }

    private static List<Throwable> failures(List<Future<BookingId>> results) {
        return results.stream()
                .filter(result -> result.state() == Future.State.FAILED)
                .map(Future::exceptionNow)
                .toList();
    }
}
