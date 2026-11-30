package com.arcadiaeditions.payments.processing.adapters.events;

import static org.junit.jupiter.api.Assertions.*;

import com.arcadiaeditions.orders.checkout.events.avro.OrderConfirmationRejected;
import com.arcadiaeditions.payments.processing.asyncapi.client.IOrderConfirmationRejectedEventV1ConsumerService;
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
 * order-confirmation-rejected-event-v1 -> voidPayment. In-memory service, no Spring context.
 */
class OrderConfirmationRejectedConsumerServiceTest {

    ServicesInMemoryConfig context = new ServicesInMemoryConfig();

    OrderConfirmationRejectedConsumerService consumer =
            new OrderConfirmationRejectedConsumerService(context.paymentsProcessingService());

    PaymentRepositoryInMemory paymentRepository = context.paymentRepository();

    @BeforeEach
    void setUp() {
        context.reloadTestData();
    }

    /**
     * C-05: OrderConfirmationRejected reason STOCK_NOT_HELD. customerId and rejectedAt have no target. ORD-005 is
     * AUTHORIZED; the stand-in voids it and emits only PaymentVoided.
     */
    @Test
    void orderConfirmationRejectedStockNotHeldVoidsAuthorizedPayment() {
        var payload = new OrderConfirmationRejected("ORD-005", "CUST-OTHER", "STOCK_NOT_HELD", "2026-01-01T00:00:00Z");

        consumer.onOrderConfirmationRejectedEventV1(
                payload, new IOrderConfirmationRejectedEventV1ConsumerService.OrderConfirmationRejectedHeaders());

        assertVoided("ORD-005", "CUST-005", "STANDIN-ORD-005", "STOCK_NOT_HELD", "2026-10-14T09:50:35Z");
    }

    /**
     * C-06: OrderConfirmationRejected reason ORDER_CANCELLED. ORD-006 is AUTHORIZED; the stand-in voids it and emits
     * only PaymentVoided.
     */
    @Test
    void orderConfirmationRejectedOrderCancelledVoidsAuthorizedPayment() {
        var payload = new OrderConfirmationRejected("ORD-006", "CUST-OTHER", "ORDER_CANCELLED", "2026-01-01T00:00:00Z");

        consumer.onOrderConfirmationRejectedEventV1(
                payload, new IOrderConfirmationRejectedEventV1ConsumerService.OrderConfirmationRejectedHeaders());

        assertVoided("ORD-006", "CUST-006", "STANDIN-ORD-006", "ORDER_CANCELLED", "2026-10-14T09:50:36Z");
    }

    /** C-06 redelivery: a second OrderConfirmationRejected after VOIDED emits nothing more. */
    @Test
    void orderConfirmationRejectedRedeliveryIsNoOp() {
        var producer = context.getEventsProducerInMemoryContext().paymentsProcessingEventsProducer();
        var headers = new IOrderConfirmationRejectedEventV1ConsumerService.OrderConfirmationRejectedHeaders();
        var payload = new OrderConfirmationRejected("ORD-006", "CUST-006", "ORDER_CANCELLED", "2026-10-14T09:55:00Z");
        var again = new OrderConfirmationRejected("ORD-006", "CUST-OTHER", "redelivered", "2026-01-01T00:00:00Z");

        consumer.onOrderConfirmationRejectedEventV1(payload, headers);
        consumer.onOrderConfirmationRejectedEventV1(again, headers);

        var saved = paymentRepository.findByOrderId("ORD-006").orElseThrow();
        assertEquals(PaymentStatus.VOIDED, saved.getStatus());
        assertEquals(TestClock.NOW, saved.getVoidedAt());
        assertNull(saved.getVoidFailedAt());
        assertEquals("ORDER_CANCELLED", saved.getFailureReason());
        assertEquals("CUST-006", saved.getCustomerId());
        assertEquals(1, producer.getOnPaymentVoidedCapturedMessages().size());
        assertEquals(
                1,
                producer.getCapturedMessages().values().stream()
                        .mapToInt(List::size)
                        .sum());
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
