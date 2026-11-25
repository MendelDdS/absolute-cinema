package com.cinema.booking.adapter.out.persistence.repository;

import com.cinema.booking.adapter.out.persistence.entity.BookingJpaEntity;
import org.jspecify.annotations.NonNull;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface BookingJpaRepository extends JpaRepository<BookingJpaEntity, UUID> {

    @Override
    @EntityGraph(attributePaths = "seats")
    Optional<BookingJpaEntity> findById(@NonNull UUID id);
}
