package com.cinema.booking.adapter.out.persistence;

import com.cinema.booking.IntegrationTest;
import com.cinema.booking.application.port.out.BookingRepository;
import com.cinema.booking.application.port.out.SessionRepository;
import com.cinema.booking.domain.exception.SeatsUnavailableException;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.*;

class BookingPersistenceAdapterIntegrationTest extends IntegrationTest {

    private static final Instant EXPIRES_AT = Instant.parse("2030-01-10T21:10:00Z");
    private static final Instant NOW = Instant.parse("2030-01-10T11:00:00Z");

    @Autowired
    private BookingRepository bookings;
    @Autowired
    private SessionRepository sessions;
    @Autowired
    private TransactionTemplate tx;

    private final SessionId sessionId = new SessionId(UUID.randomUUID());

    @BeforeEach
    void saveSession() {
        sessions.save(Session.register(sessionId, Instant.parse("2030-01-10T22:00:00Z"), Money.of("30.00"),
                List.of(new SeatCode("A1"), new SeatCode("A2"), new SeatCode("B1"))));
    }

    @Test
    @DisplayName("deve salvar e ler a reserva")
    void savesAndReadsBooking() {
        Booking booking = booking(BookingStatus.HELD, "A1", "B1");
        bookings.save(booking);

        Booking found = bookings.findById(booking.getId()).orElseThrow();

        assertThat(found.getSessionId()).isEqualTo(sessionId);
        assertThat(found.getStatus()).isEqualTo(BookingStatus.HELD);
        assertThat(found.getExpiresAt()).isEqualTo(EXPIRES_AT);
        assertThat(found.getSeats()).extracting(SeatCode::value).containsExactlyInAnyOrder("A1", "B1");
    }

    @Test
    @DisplayName("deve rejeitar assento já reservado")
    void rejectsSeatAlreadyHeld() {
        Booking booking = booking(BookingStatus.HELD,   "A1", "A2");
        bookings.save(booking);

        Booking secondBooking = booking(BookingStatus.HELD, "A2", "B1");

        assertThatThrownBy(() -> bookings.save(secondBooking))
                .isInstanceOf(SeatsUnavailableException.class);

        assertThat(bookings.findById(secondBooking.getId())).isEmpty();
    }

    @Test
    @DisplayName("deve reservar assento liberado por inatividade")
    void allowsSeatReleasedByInactiveBooking() {
        Booking booking = booking(BookingStatus.EXPIRED,   "A1");
        bookings.save(booking);

        Booking secondBooking = booking(BookingStatus.HELD, "A1");
        bookings.save(secondBooking);

        assertThat(bookings.findById(secondBooking.getId())).isPresent();
    }

    @Test
    @DisplayName("deve rejeitar reserva de assento fora da sessão")
    void rejectsSeatsOutsideSession() {
        Booking booking = booking(BookingStatus.HELD,   "Z1");

        assertThatThrownBy(() -> bookings.save(booking))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("deve buscar só os holds vencidos, do mais antigo para o mais novo, até o limite")
    void findsExpiredHoldsOldestFirstUpToLimit() {
        Booking newer = booking(BookingStatus.HELD, NOW, "A2");
        Booking older = booking(BookingStatus.HELD, NOW.minusSeconds(3600), "A1");
        bookings.save(newer);
        bookings.save(older);
        bookings.save(booking(BookingStatus.HELD, NOW.plusSeconds(1), "B1"));
        bookings.save(booking(BookingStatus.EXPIRED, NOW.minusSeconds(7200), "A1"));

        List<Booking> all = tx.execute(status -> bookings.findExpiredHolds(NOW, 10));
        List<Booking> firstOnly = tx.execute(status -> bookings.findExpiredHolds(NOW, 1));

        assertThat(all)
                .extracting(Booking::getId)
                .containsExactly(older.getId(), newer.getId());
        assertThat(firstOnly)
                .extracting(Booking::getId)
                .containsExactly(older.getId());
    }

    @Test
    @DisplayName("deve gravar a expiração de uma reserva existente e liberar os assentos")
    void savesExpirationAndReleasesSeats() {
        Booking held = booking(BookingStatus.HELD, NOW.minusSeconds(60), "A1", "A2");
        bookings.save(held);

        tx.executeWithoutResult(status -> {
            Booking found = bookings.findExpiredHolds(NOW, 10).getFirst();
            found.expire(Clock.fixed(NOW, ZoneOffset.UTC));
            bookings.save(found);
        });

        assertThat(bookings.findById(held.getId()).orElseThrow().getStatus()).isEqualTo(BookingStatus.EXPIRED);
        assertThatCode(() -> bookings.save(booking(BookingStatus.HELD, "A1", "A2")))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("deve exigir uma transação ao buscar holds vencidos")
    void requiresTransactionToFindExpiredHolds() {
        assertThatThrownBy(() -> bookings.findExpiredHolds(NOW, 10))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    @DisplayName("deve carregar a reserva com trava")
    void findsBookingForUpdate() {
        Booking booking = booking(BookingStatus.HELD, "A1", "B1");
        bookings.save(booking);

        Optional<Booking> found = tx.execute(status -> bookings.findByIdForUpdate(booking.getId()));

        assertThat(found).hasValueSatisfying(b -> {
            assertThat(b.getStatus()).isEqualTo(BookingStatus.HELD);
            assertThat(b.getSeats()).extracting(SeatCode::value).containsExactlyInAnyOrder("A1", "B1");
        });
    }

    @Test
    @DisplayName("deve devolver vazio ao carregar com trava uma reserva inexistente")
    void returnsEmptyForUnknownBookingForUpdate() {
        Optional<Booking> found = tx.execute(status -> bookings.findByIdForUpdate(BookingId.generate()));

        assertThat(found).isEmpty();
    }

    @Test
    @DisplayName("deve exigir uma transação ao carregar a reserva com trava")
    void requiresTransactionToFindForUpdate() {
        assertThatThrownBy(() -> bookings.findByIdForUpdate(BookingId.generate()))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    @DisplayName("o job de expiração deve pular a reserva travada por outra transação")
    void expirationJobSkipsBookingLockedForUpdate() {
        Booking held = booking(BookingStatus.HELD, NOW.minusSeconds(60), "A1");
        bookings.save(held);
        Supplier<List<Booking>> job = () -> tx.execute(status -> bookings.findExpiredHolds(NOW, 10));

        List<Booking> seenWhileLocked = tx.execute(status -> {
            bookings.findByIdForUpdate(held.getId()).orElseThrow();
            return CompletableFuture.supplyAsync(job).join();
        });
        List<Booking> seenAfter = job.get();

        assertThat(seenWhileLocked).isEmpty();
        assertThat(seenAfter).extracting(Booking::getId).containsExactly(held.getId());
    }

    private Booking booking(BookingStatus status, String... seats) {
        return booking(status, EXPIRES_AT, seats);
    }

    private Booking booking(BookingStatus status, Instant expiresAt, String... seats) {
        return Booking.restore(BookingId.generate(), sessionId,
                Arrays.stream(seats).map(SeatCode::new).toList(), status, expiresAt);
    }
}
