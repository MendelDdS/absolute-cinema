package com.cinema.booking.domain.model.booking;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import static org.assertj.core.api.Assertions.assertThat;

class BookingStatusTest {

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = {"HELD", "PAYMENT_PENDING", "CONFIRMED"})
    @DisplayName("status ativos ocupam assentos")
    void activeStatusesOccupySeats(BookingStatus status) {
        assertThat(status.occupiesSeats()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = {"HELD", "PAYMENT_PENDING", "CONFIRMED"}, mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("status encerrados liberam assentos")
    void finishedStatusesReleaseSeats(BookingStatus status) {
        assertThat(status.occupiesSeats()).isFalse();
    }
}
