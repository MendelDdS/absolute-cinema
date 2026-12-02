package com.cinema.booking.adapter.out.outbox;

import com.cinema.booking.adapter.out.kafka.PublishedTopics;
import com.cinema.booking.adapter.out.kafka.message.PaymentRequestedMessage;
import com.cinema.booking.application.port.out.BookingEventPublisher;
import com.cinema.booking.domain.model.booking.PaymentRequested;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

@Component
class OutboxBookingEventPublisher implements BookingEventPublisher {
    private final OutboxJpaRepository repository;
    private final JsonMapper jsonMapper;

    OutboxBookingEventPublisher(OutboxJpaRepository repository, JsonMapper jsonMapper) {
        this.repository = repository;
        this.jsonMapper = jsonMapper;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(PaymentRequested event) {
        PaymentRequestedMessage message = PaymentRequestedMessage.from(event);
        repository.save(new OutboxEventJpaEntity(
                UUID.randomUUID(),
                event.bookingId().value(),
                PublishedTopics.PAYMENT_REQUESTED,
                "PaymentRequested",
                jsonMapper.writeValueAsString(message),
                event.occurredAt()));
    }
}
