package com.cinema.booking.adapter.in.kafka;

import com.cinema.booking.IntegrationTest;
import com.cinema.booking.application.port.out.SessionRepository;
import com.cinema.booking.domain.model.session.SeatCode;
import com.cinema.booking.domain.model.session.Session;
import com.cinema.booking.domain.model.session.SessionId;
import com.cinema.booking.domain.model.shared.Money;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.kafka.test.utils.KafkaTestUtils;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

class SessionScheduledListenerIntegrationTest extends IntegrationTest {

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;
    @Autowired
    private SessionRepository sessions;
    @Autowired
    private KafkaConnectionDetails kafka;

    @Test
    @DisplayName("deve registrar a sessão recebida pelo evento")
    void registersSessionFromEvent() {
        UUID sessionId = UUID.randomUUID();

        send(UUID.randomUUID(), sessionId, "30.00");

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(sessions.findById(new SessionId(sessionId))).isPresent());

        Session session = sessions.findById(new SessionId(sessionId)).orElseThrow();
        assertThat(session.getPrice()).isEqualTo(Money.of("30.00"));
        assertThat(session.getSeats()).extracting(SeatCode::value).containsExactly("B1", "A1", "A2");
    }

    @Test
    @DisplayName("deve ignorar evento repetido")
    void ignoresDuplicateEvent() {
        UUID eventId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID markerSessionId = UUID.randomUUID();

        send(eventId, sessionId, "30.00");
        send(eventId, sessionId, "99.00");
        send(UUID.randomUUID(), markerSessionId, "10.00");

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(sessions.findById(new SessionId(markerSessionId))).isPresent());

        assertThat(sessions.findById(new SessionId(sessionId)).orElseThrow().getPrice())
                .isEqualTo(Money.of("30.00"));
    }

    @Test
    @DisplayName("deve enviar mensagem inválida para a DLQ sem travar as seguintes")
    void sendsInvalidMessageToDlqAndKeepsConsuming() {
        UUID poisonEventId = UUID.randomUUID();
        String poisonKey = UUID.randomUUID().toString();
        UUID markerSessionId = UUID.randomUUID();

        sendRaw(poisonEventId, poisonKey, "{isto não é json");
        send(UUID.randomUUID(), markerSessionId, "10.00");

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(sessions.findById(new SessionId(markerSessionId))).isPresent());

        ConsumerRecord<String, String> dead = readFromDlq(poisonKey);
        assertThat(dead.value()).isEqualTo("{isto não é json");
        assertThat(header(dead, "eventId")).isEqualTo(poisonEventId.toString());
        assertThat(header(dead, KafkaHeaders.DLT_ORIGINAL_TOPIC)).isEqualTo(KafkaTopics.SESSION_SCHEDULED);

        Integer marked = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM processed_events WHERE event_id = ?", Integer.class, poisonEventId);
        assertThat(marked).isZero();
    }

    @Test
    @DisplayName("deve enviar mensagem com código de assento inválido para a DLQ")
    void sendsInvalidSeatCodeToDlq() {
        UUID eventId = UUID.randomUUID();
        UUID invalidSessionId = UUID.randomUUID();
        UUID markerSessionId = UUID.randomUUID();

        String payload = """
                {"sessionId":"%s","movieId":"%s","roomId":"%s",\
                "startsAt":"2030-01-10T22:00:00Z","endsAt":"2030-01-11T00:15:00Z",\
                "price":%s,"seatCodes":["B1","a1"],"occurredAt":"2030-01-01T12:00:00Z"}"""
                .formatted(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "30.00");

        sendRaw(eventId, invalidSessionId.toString(), payload);
        send(UUID.randomUUID(), markerSessionId, "10.00");

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(sessions.findById(new SessionId(markerSessionId))).isPresent());

        assertThat(sessions.findById(new SessionId(invalidSessionId))).isEmpty();
        assertThat(readFromDlq(invalidSessionId.toString()).value()).isEqualTo(payload);

        Integer marked = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM processed_events WHERE event_id = ?", Integer.class, eventId);
        assertThat(marked).isZero();
    }

    private void send(UUID eventId, UUID sessionId, String price) {
        String payload = """
                {"sessionId":"%s","movieId":"%s","roomId":"%s",\
                "startsAt":"2030-01-10T22:00:00Z","endsAt":"2030-01-11T00:15:00Z",\
                "price":%s,"seatCodes":["B1","A1","A2"],"occurredAt":"2030-01-01T12:00:00Z"}"""
                .formatted(sessionId, UUID.randomUUID(), UUID.randomUUID(), price);
        sendRaw(eventId, sessionId.toString(), payload);
    }

    private void sendRaw(UUID eventId, String key, String payload) {
        ProducerRecord<String, String> record = new ProducerRecord<>(KafkaTopics.SESSION_SCHEDULED, key, payload);
        record.headers().add("eventId", eventId.toString().getBytes(StandardCharsets.UTF_8));
        record.headers().add("eventType", "SessionScheduled".getBytes(StandardCharsets.UTF_8));
        kafkaTemplate.send(record).join();
    }

    private ConsumerRecord<String, String> readFromDlq(String key) {
        Map<String, Object> props = KafkaTestUtils.consumerProps(
                String.join(",", kafka.getBootstrapServers()), "dlq-test-" + UUID.randomUUID());
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);

        try (Consumer<String, String> consumer = new KafkaConsumer<>(props)) {
            consumer.subscribe(List.of(KafkaTopics.SESSION_SCHEDULED_DLQ));
            List<ConsumerRecord<String, String>> received = new ArrayList<>();

            await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
                consumer.poll(Duration.ofMillis(500)).forEach(received::add);
                assertThat(received).anyMatch(r -> key.equals(r.key()));
            });
            return received.stream().filter(r -> key.equals(r.key())).findFirst().orElseThrow();
        }
    }

    private static String header(ConsumerRecord<String, String> record, String name) {
        return new String(record.headers().lastHeader(name).value(), StandardCharsets.UTF_8);
    }
}
