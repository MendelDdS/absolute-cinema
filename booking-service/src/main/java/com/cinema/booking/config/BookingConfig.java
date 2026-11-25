package com.cinema.booking.config;

import com.cinema.booking.domain.model.booking.BookingPolicy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class BookingConfig {

    @Bean
    public BookingPolicy bookingPolicy(@Value("${booking.hold-duration}") String holdDuration) {
        return new BookingPolicy(Duration.parse(holdDuration));
    }
}
