package com.cinema.booking.adapter.out.persistence.repository;

import com.cinema.booking.adapter.out.persistence.entity.BookingJpaEntity;
import org.jspecify.annotations.NonNull;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingJpaRepository extends JpaRepository<BookingJpaEntity, UUID> {

    @Override
    @EntityGraph(attributePaths = "seats")
    Optional<BookingJpaEntity> findById(@NonNull UUID id);

    @Query(value = "SELECT * FROM bookings WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<BookingJpaEntity> findByIdForUpdate(@Param("id") UUID id);

    @Query(value = """
            SELECT * FROM bookings
            WHERE status = 'HELD' AND expires_at <= :now
            ORDER BY expires_at
            LIMIT :limit
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<BookingJpaEntity> findExpiredHolds(@Param("now") Instant now, @Param("limit") int limit);
}
