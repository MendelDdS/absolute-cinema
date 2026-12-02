package com.cinema.booking.config;

import com.cinema.booking.adapter.in.kafka.KafkaTopics;
import com.cinema.booking.adapter.out.kafka.PublishedTopics;
import com.cinema.booking.domain.exception.DomainException;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;
import tools.jackson.core.JacksonException;

@Configuration
public class KafkaConfig {

    private static final long RETRY_INTERVAL_MS = 1000L;
    private static final long MAX_RETRIES = 2L;

    @Bean
    NewTopic sessionScheduledDlqTopic() {
        return TopicBuilder.name(KafkaTopics.SESSION_SCHEDULED_DLQ).partitions(1).replicas(1).build();
    }

    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<Object, Object> kafkaTemplate) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate,
                (record, exception) -> new TopicPartition(record.topic() + ".dlq", -1));
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, new FixedBackOff(RETRY_INTERVAL_MS, MAX_RETRIES));
        handler.addNotRetryableExceptions(JacksonException.class, IllegalArgumentException.class, DomainException.class);
        return handler;
    }

    @Bean
    NewTopic paymentRequestedTopic() {
        return TopicBuilder.name(PublishedTopics.PAYMENT_REQUESTED)
                .partitions(3)
                .replicas(1)
                .build();
    }
}
