package com.cinema.booking.domain.model.shared;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MoneyTest {

    @Test
    @DisplayName("deve retornar o valor multiplicado de acordo com a quantidade passada")
    void multipliesByQuantity() {
        Money money = Money.of("30.00");

        assertThat(money.times(3)).isEqualTo(Money.of("90.00"));
    }
}
