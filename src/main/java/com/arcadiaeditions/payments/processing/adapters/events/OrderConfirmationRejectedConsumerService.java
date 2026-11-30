package com.arcadiaeditions.payments.processing.adapters.events;

import com.arcadiaeditions.orders.checkout.events.avro.OrderConfirmationRejected;
import com.arcadiaeditions.payments.processing.asyncapi.client.IOrderConfirmationRejectedEventV1ConsumerService;
import com.arcadiaeditions.payments.processing.core.inbound.PaymentsProcessingService;
import org.springframework.stereotype.Component;

/**
 * Inbound adapter: order-confirmation-rejected-event-v1 -> PaymentsProcessingService.voidPayment.
 * The generator does not emit adapters for AsyncAPIGenerator interfaces.
 */
@Component
public class OrderConfirmationRejectedConsumerService implements IOrderConfirmationRejectedEventV1ConsumerService {

    private final PaymentsProcessingService paymentsProcessingService;

    private final OrderConfirmationRejectedConsumerMapper mapper = OrderConfirmationRejectedConsumerMapper.INSTANCE;

    public OrderConfirmationRejectedConsumerService(PaymentsProcessingService paymentsProcessingService) {
        this.paymentsProcessingService = paymentsProcessingService;
    }

    @Override
    public void onOrderConfirmationRejectedEventV1(
            OrderConfirmationRejected payload, OrderConfirmationRejectedHeaders headers) {
        paymentsProcessingService.voidPayment(mapper.asVoidPaymentInput(payload));
    }
}
