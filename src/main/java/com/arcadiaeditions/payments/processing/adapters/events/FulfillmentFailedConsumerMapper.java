package com.arcadiaeditions.payments.processing.adapters.events;

import com.arcadiaeditions.fulfillment.shipping.events.avro.FulfillmentFailed;
import com.arcadiaeditions.payments.processing.core.inbound.dtos.VoidPaymentInput;
import org.mapstruct.Mapper;
import org.mapstruct.factory.Mappers;

/**
 * fulfillment-failed-event-v1 -> VoidPaymentInput. Event fields mapped: orderId, reason.
 * FulfillmentFailed.fulfillmentId, customerId and failedAt have no target. Avro strings are CharSequence.
 */
@Mapper
public interface FulfillmentFailedConsumerMapper {

    FulfillmentFailedConsumerMapper INSTANCE = Mappers.getMapper(FulfillmentFailedConsumerMapper.class);

    VoidPaymentInput asVoidPaymentInput(FulfillmentFailed event);

    default String map(CharSequence value) {
        return value != null ? value.toString() : null;
    }
}
