package com.arcadiaeditions.payments.processing.adapters.events;

import com.arcadiaeditions.orders.checkout.events.avro.OrderConfirmationRejected;
import com.arcadiaeditions.payments.processing.core.inbound.dtos.VoidPaymentInput;
import org.mapstruct.Mapper;
import org.mapstruct.factory.Mappers;

/**
 * order-confirmation-rejected-event-v1 -> VoidPaymentInput. Event fields mapped: orderId, reason.
 * OrderConfirmationRejected.customerId and rejectedAt have no target. Avro strings are CharSequence.
 */
@Mapper
public interface OrderConfirmationRejectedConsumerMapper {

    OrderConfirmationRejectedConsumerMapper INSTANCE = Mappers.getMapper(OrderConfirmationRejectedConsumerMapper.class);

    VoidPaymentInput asVoidPaymentInput(OrderConfirmationRejected event);

    default String map(CharSequence value) {
        return value != null ? value.toString() : null;
    }
}
