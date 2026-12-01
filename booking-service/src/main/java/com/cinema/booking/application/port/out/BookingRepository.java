package com.cinema.booking.application.port.out;

import com.cinema.booking.domain.model.booking.Booking;
import com.cinema.booking.domain.model.booking.BookingId;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface BookingRepository {
    void save(Booking booking);

    Optional<Booking> findById(BookingId id);

    /**
     * Holds vencidos ({@code expiresAt <= now}), do mais antigo para o mais novo, até {@code limit}.
     * Trava as reservas devolvidas até o fim da transação e pula as que outra transação já travou.
     */
    List<Booking> findExpiredHolds(Instant now, int limit);

    /**
     * Carrega a reserva e trava a linha até o fim da transação, para que nenhuma outra transição
     * (incluindo o job de expiração) a altere no meio. Exige uma transação ativa.
     */
    Optional<Booking> findByIdForUpdate(BookingId id);
}
