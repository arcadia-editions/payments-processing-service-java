package com.arcadiaeditions.payments.processing.infrastructure.kafka;

import static org.assertj.core.api.Assertions.assertThat;

import com.arcadiaeditions.orders.checkout.events.avro.OrderConfirmationRejected;
import com.arcadiaeditions.orders.checkout.events.avro.OrderCreated;
import com.arcadiaeditions.payments.processing.config.DockerComposeInitializer;
import com.arcadiaeditions.payments.processing.events.avro.PaymentAuthorized;
import com.arcadiaeditions.payments.processing.events.avro.PaymentVoided;
import java.time.Duration;
import java.util.UUID;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/** Payments side of the late authorization path of place-order-flow. Real Kafka and schema registry (docker compose). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
@DockerComposeInitializer.EnableDockerCompose
class PlaceOrderFlowLateAuthorizationIntegrationTest {

    @Autowired
    KafkaProperties kafkaProperties;

    @Value("${app.kafka.topics.order-created-event-v1.topic}")
    String orderCreatedTopic;

    @Value("${app.kafka.topics.order-confirmation-rejected-event-v1.topic}")
    String orderConfirmationRejectedTopic;

    @Test
    void stockNotHeld() {
        assertVoidedOnRejection("STOCK_NOT_HELD");
    }

    @Test
    void orderCancelled() {
        assertVoidedOnRejection("ORDER_CANCELLED");
    }

    private void assertVoidedOnRejection(String reason) {
        String orderId = "ORD-" + UUID.randomUUID();
        try (var events = new FlowEvents(kafkaProperties, orderId);
                var producer = new KafkaProducer<Object, Object>(kafkaProperties.buildProducerProperties())) {
            producer.send(new ProducerRecord<>(
                    orderCreatedTopic,
                    null,
                    new OrderCreated(orderId, 1, "CUST-098", "c098@example.com", "pm_ok", 25.0, "EUR")));
            producer.flush();
            events.await(PaymentAuthorized.class);

            producer.send(new ProducerRecord<>(
                    orderConfirmationRejectedTopic,
                    null,
                    new OrderConfirmationRejected(orderId, "CUST-098", reason, "2026-10-14T10:00:00Z")));
            producer.flush();
            events.await(PaymentVoided.class);
            events.quiet(Duration.ofSeconds(3));

            assertThat(events.types()).containsExactlyInAnyOrder(PaymentAuthorized.class, PaymentVoided.class);
            assertThat(events.first(PaymentVoided.class).getReason().toString()).isEqualTo(reason);
        }
    }
}
