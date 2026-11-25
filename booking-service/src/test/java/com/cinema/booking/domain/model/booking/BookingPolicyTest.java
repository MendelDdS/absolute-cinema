package com.cinema.booking.domain.model.booking;

import com.cinema.booking.domain.exception.DomainException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BookingPolicyTest {
    @Test
    @DisplayName("deve rejeitar prazo zero")
    void rejectsZeroDuration() {
        assertThatThrownBy(() -> new BookingPolicy(Duration.ZERO))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("positivo");
    }
}
