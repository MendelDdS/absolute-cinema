package com.cinema.booking.adapter.in.kafka;

public final class KafkaTopics {
    public static final String SESSION_SCHEDULED = "catalog.session.scheduled";
    public static final String SESSION_SCHEDULED_DLQ = SESSION_SCHEDULED + ".dlq";

    private KafkaTopics() {}
}
