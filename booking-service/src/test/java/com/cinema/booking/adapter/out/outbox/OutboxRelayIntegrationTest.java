package com.cinema.booking.adapter.out.outbox;

import com.cinema.booking.IntegrationTest;
import com.cinema.booking.adapter.out.kafka.PublishedTopics;
import com.cinema.booking.adapter.out.kafka.message.PaymentRequestedMessage;
import com.cinema.booking.application.port.out.BookingEventPublisher;
import com.cinema.booking.domain.model.booking.BookingId;
import com.cinema.booking.domain.model.booking.PaymentRequested;
import com.cinema.booking.domain.model.shared.Money;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

class OutboxRelayIntegrationTest extends IntegrationTest {

    @Autowired
    private BookingEventPublisher eventPublisher;
    @Autowired
    private TransactionTemplate tx;
    @Autowired
    private KafkaConnectionDetails kafka;
    @Autowired
    private JsonMapper jsonMapper;

    @Test
    @DisplayName("pagamento solicitado deve chegar ao tópico com chave, headers e payload")
    void publishesPaymentRequestedToKafka() {
        // 1. Publica o evento dentro de uma transação (como o service fará na Parte 3)
        PaymentRequested event = paymentRequested();
        String key = event.bookingId().value().toString();

        tx.executeWithoutResult(status -> eventPublisher.publish(event));

        // 2. Monta um consumer Kafka só para o teste
        Map<String, Object> props = KafkaTestUtils.consumerProps(
                String.join(",", kafka.getBootstrapServers()), "outbox-relay-test");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);

        try (Consumer<String, String> consumer = new KafkaConsumer<>(props)) {
            consumer.subscribe(List.of(PublishedTopics.PAYMENT_REQUESTED));
            List<ConsumerRecord<String, String>> received = new ArrayList<>();

            // 3. Espera o relay enviar (ele roda a cada 1 s)
            await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
                consumer.poll(Duration.ofMillis(500)).forEach(received::add);
                assertThat(received).anyMatch(r -> key.equals(r.key()));
            });

            ConsumerRecord<String, String> record = received.stream()
                    .filter(r -> key.equals(r.key()))
                    .findFirst()
                    .orElseThrow();

            // 4. Confere o header e o conteúdo
            String eventType = new String(record.headers().lastHeader("eventType").value(), StandardCharsets.UTF_8);
            assertThat(eventType).isEqualTo("PaymentRequested");

            PaymentRequestedMessage message = jsonMapper.readValue(record.value(), PaymentRequestedMessage.class);
            assertThat(message).isEqualTo(new PaymentRequestedMessage(
                    event.bookingId().value(), new BigDecimal("60.00"), "2030-01-10T21:05:00Z"));
        }
    }

    @Test
    @DisplayName("deve exigir uma transação ao publicar o evento")
    void requiresTransactionToPublish() {
        assertThatThrownBy(() -> eventPublisher.publish(paymentRequested()))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    private PaymentRequested paymentRequested() {
        return new PaymentRequested(BookingId.generate(), Money.of("60.00"), Instant.parse("2030-01-10T21:05:00Z"));
    }
}
