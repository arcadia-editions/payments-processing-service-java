package com.arcadiaeditions.payments.processing.adapters.events;

import static org.junit.jupiter.api.Assertions.*;

import com.arcadiaeditions.fulfillment.shipping.events.avro.FulfillmentFailed;
import com.arcadiaeditions.payments.processing.asyncapi.client.IFulfillmentFailedEventV1ConsumerService;
import com.arcadiaeditions.payments.processing.config.ServicesInMemoryConfig;
import com.arcadiaeditions.payments.processing.config.TestClock;
import com.arcadiaeditions.payments.processing.core.domain.PaymentStatus;
import com.arcadiaeditions.payments.processing.events.avro.PaymentVoided;
import com.arcadiaeditions.payments.processing.infrastructure.jpa.inmemory.PaymentRepositoryInMemory;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * fulfillment-failed-event-v1 -> voidPayment. In-memory service, no Spring context.
 */
class FulfillmentFailedConsumerServiceTest {

    ServicesInMemoryConfig context = new ServicesInMemoryConfig();

    FulfillmentFailedConsumerService consumer =
            new FulfillmentFailedConsumerService(context.paymentsProcessingService());

    PaymentRepositoryInMemory paymentRepository = context.paymentRepository();

    @BeforeEach
    void setUp() {
        context.reloadTestData();
    }

    /**
     * C-02: FulfillmentFailed carries orderId and reason carrier_unavailable. fulfillmentId, customerId and failedAt
     * have no target. ORD-002 is AUTHORIZED; the stand-in voids it. Result shape C-04: VOIDED, one PaymentVoided.
     */
    @Test
    void fulfillmentFailedVoidsAuthorizedPayment() {
        var payload = new FulfillmentFailed(
                "FUL-002", "ORD-002", "CUST-OTHER", "carrier_unavailable", "2026-01-01T00:00:00Z");

        consumer.onFulfillmentFailedEventV1(
                payload, new IFulfillmentFailedEventV1ConsumerService.FulfillmentFailedHeaders());

        assertVoided("ORD-002", "CUST-002", "STANDIN-ORD-002", "carrier_unavailable", "2026-10-14T09:50:32Z");
    }

    /** C-02 redelivery: a second FulfillmentFailed after VOIDED emits nothing more and does not overwrite the reason. */
    @Test
    void fulfillmentFailedRedeliveryIsNoOp() {
        var producer = context.getEventsProducerInMemoryContext().paymentsProcessingEventsProducer();
        var headers = new IFulfillmentFailedEventV1ConsumerService.FulfillmentFailedHeaders();
        var payload = new FulfillmentFailed(
                "FUL-002", "ORD-002", "CUST-OTHER", "carrier_unavailable", "2026-01-01T00:00:00Z");
        var again = new FulfillmentFailed("FUL-002", "ORD-002", "CUST-OTHER", "redelivered", "2026-01-01T00:00:00Z");

        consumer.onFulfillmentFailedEventV1(payload, headers);
        consumer.onFulfillmentFailedEventV1(again, headers);

        var saved = paymentRepository.findByOrderId("ORD-002").orElseThrow();
        assertEquals(PaymentStatus.VOIDED, saved.getStatus());
        assertEquals(TestClock.NOW, saved.getVoidedAt());
        assertNull(saved.getVoidFailedAt());
        assertEquals("carrier_unavailable", saved.getFailureReason());
        assertEquals("CUST-002", saved.getCustomerId());
        assertEquals(1, producer.getOnPaymentVoidedCapturedMessages().size());
        assertEquals(
                1,
                producer.getCapturedMessages().values().stream()
                        .mapToInt(List::size)
                        .sum());
    }

    /**
     * C-04 is already VOIDED. The message reason is not the fixture reason: a real call would overwrite
     * failureReason and move voidedAt to now. Fixed fixture values, because the in-memory repo returns the same
     * instance.
     */
    @Test
    void fulfillmentFailedOnVoidedPaymentIsNoOp() {
        var producer = context.getEventsProducerInMemoryContext().paymentsProcessingEventsProducer();
        var payload = new FulfillmentFailed("FUL-004", "ORD-004", "CUST-OTHER", "redelivered", "2026-01-01T00:00:00Z");

        consumer.onFulfillmentFailedEventV1(
                payload, new IFulfillmentFailedEventV1ConsumerService.FulfillmentFailedHeaders());

        var saved = paymentRepository.findByOrderId("ORD-004").orElseThrow();
        assertEquals(PaymentStatus.VOIDED, saved.getStatus());
        assertEquals(Instant.parse("2026-10-14T09:51:33Z"), saved.getVoidedAt());
        assertNull(saved.getVoidFailedAt());
        assertEquals("carrier_unavailable", saved.getFailureReason());
        assertEquals("CUST-004", saved.getCustomerId());
        assertEquals("STANDIN-ORD-004", saved.getProviderReference());
        assertEquals(Instant.parse("2026-10-14T09:50:24Z"), saved.getAuthorizedAt());
        assertEquals(1, saved.getAttemptCount());
        assertTrue(producer.getCapturedMessages().values().stream().allMatch(List::isEmpty));
    }

    private void assertVoided(
            String orderId, String customerId, String providerReference, String reason, String authorizedAt) {
        var producer = context.getEventsProducerInMemoryContext().paymentsProcessingEventsProducer();
        var saved = paymentRepository.findByOrderId(orderId).orElseThrow();
        assertEquals(PaymentStatus.VOIDED, saved.getStatus());
        assertEquals(TestClock.NOW, saved.getVoidedAt());
        assertNull(saved.getVoidFailedAt());
        assertEquals(reason, saved.getFailureReason());
        assertEquals(customerId, saved.getCustomerId());
        assertEquals(providerReference, saved.getProviderReference());
        assertEquals(Instant.parse(authorizedAt), saved.getAuthorizedAt());
        assertNull(saved.getFailedAt());
        assertEquals(1, saved.getAttemptCount());

        assertEquals(1, producer.getOnPaymentVoidedCapturedMessages().size());
        assertTrue(producer.getOnPaymentVoidFailedCapturedMessages().isEmpty());
        assertEquals(
                1,
                producer.getCapturedMessages().values().stream()
                        .mapToInt(List::size)
                        .sum());
        var event = (PaymentVoided)
                producer.getOnPaymentVoidedCapturedMessages().get(0).getPayload();
        assertEquals(orderId, event.getOrderId().toString());
        assertEquals(customerId, event.getCustomerId().toString());
        assertEquals(providerReference, event.getProviderReference().toString());
        assertEquals(reason, event.getReason().toString());
        assertEquals(TestClock.NOW.toString(), event.getVoidedAt().toString());
    }
}
