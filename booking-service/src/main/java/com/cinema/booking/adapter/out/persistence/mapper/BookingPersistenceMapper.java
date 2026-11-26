package com.cinema.booking.adapter.out.persistence.mapper;

import com.cinema.booking.adapter.out.persistence.entity.BookingJpaEntity;
import com.cinema.booking.adapter.out.persistence.entity.BookingSeatJpaEmbeddable;
import com.cinema.booking.domain.model.booking.Booking;
import com.cinema.booking.domain.model.booking.BookingId;
import com.cinema.booking.domain.model.booking.BookingStatus;
import com.cinema.booking.domain.model.session.SeatCode;
import com.cinema.booking.domain.model.session.SessionId;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class BookingPersistenceMapper {

    public BookingJpaEntity toEntity(Booking booking) {
        boolean active = booking.getStatus().occupiesSeats();
        // Ordem fixa de inserção: todas as transações travam os assentos no índice na mesma ordem,
        // o que evita deadlock entre reservas simultâneas com assentos em comum.
        List<BookingSeatJpaEmbeddable> seats = booking.getSeats().stream()
                .map(SeatCode::value)
                .sorted()
                .map(seatCode -> new BookingSeatJpaEmbeddable(
                        booking.getSessionId().value(),
                        seatCode,
                        active
                )).toList();

        return new BookingJpaEntity(
                booking.getId().value(),
                booking.getSessionId().value(),
                booking.getStatus().name(),
                booking.getExpiresAt(),
                seats
        );
    }

    public Booking toDomain(BookingJpaEntity entity) {
        List<SeatCode> seats = entity.getSeats().stream()
                .map(embeddable -> new SeatCode(embeddable.getSeatCode()))
                .toList();

        return Booking.restore(
                new BookingId(entity.getId()),
                new SessionId(entity.getSessionId()),
                seats,
                BookingStatus.valueOf(entity.getStatus()),
                entity.getExpiresAt()
        );
    }

}
