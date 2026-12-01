package com.cinema.booking.adapter.out.persistence;

import com.cinema.booking.adapter.out.persistence.mapper.BookingPersistenceMapper;
import com.cinema.booking.adapter.out.persistence.repository.BookingJpaRepository;
import com.cinema.booking.application.port.out.BookingRepository;
import com.cinema.booking.domain.exception.SeatsUnavailableException;
import com.cinema.booking.domain.model.booking.Booking;
import com.cinema.booking.domain.model.booking.BookingId;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class BookingPersistenceAdapter implements BookingRepository {
    // SQLState de unique_violation; disparado pelo índice booking_seats_active_uq (V3)
    private static final String UNIQUE_VIOLATION = "23505";

    private final BookingJpaRepository jpaRepository;
    private final BookingPersistenceMapper mapper;

    public BookingPersistenceAdapter(BookingJpaRepository jpaRepository, BookingPersistenceMapper mapper) {
        this.jpaRepository = jpaRepository;
        this.mapper = mapper;
    }

    @Override
    public void save(Booking booking) {
        try {
            jpaRepository.saveAndFlush(mapper.toEntity(booking));
        } catch (DataIntegrityViolationException e) {
            if (e.getMostSpecificCause() instanceof SQLException sql
                    && UNIQUE_VIOLATION.equals(sql.getSQLState())) {
                throw new SeatsUnavailableException();
            }
            throw e;
        }
    }

    @Override
    public Optional<Booking> findById(BookingId id) {
        return jpaRepository.findById(id.value()).map(mapper::toDomain);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Booking> findExpiredHolds(Instant now, int limit) {
        return jpaRepository.findExpiredHolds(now, limit).stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Booking> findByIdForUpdate(BookingId id) {
        return jpaRepository.findByIdForUpdate(id.value()).map(mapper::toDomain);
    }
}
