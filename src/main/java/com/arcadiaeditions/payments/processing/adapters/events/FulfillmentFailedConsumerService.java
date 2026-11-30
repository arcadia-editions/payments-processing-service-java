package com.arcadiaeditions.payments.processing.adapters.events;

import com.arcadiaeditions.fulfillment.shipping.events.avro.FulfillmentFailed;
import com.arcadiaeditions.payments.processing.asyncapi.client.IFulfillmentFailedEventV1ConsumerService;
import com.arcadiaeditions.payments.processing.core.inbound.PaymentsProcessingService;
import org.springframework.stereotype.Component;

/**
 * Inbound adapter: fulfillment-failed-event-v1 -> PaymentsProcessingService.voidPayment.
 * The generator does not emit adapters for AsyncAPIGenerator interfaces.
 */
@Component
public class FulfillmentFailedConsumerService implements IFulfillmentFailedEventV1ConsumerService {

    private final PaymentsProcessingService paymentsProcessingService;

    private final FulfillmentFailedConsumerMapper mapper = FulfillmentFailedConsumerMapper.INSTANCE;

    public FulfillmentFailedConsumerService(PaymentsProcessingService paymentsProcessingService) {
        this.paymentsProcessingService = paymentsProcessingService;
    }

    @Override
    public void onFulfillmentFailedEventV1(FulfillmentFailed payload, FulfillmentFailedHeaders headers) {
        paymentsProcessingService.voidPayment(mapper.asVoidPaymentInput(payload));
    }
}
