package com.fooddelivery.common.events;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.math.BigDecimal;
import java.util.UUID;

@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class PaymentCompletedEvent extends BaseEvent {

    private Long orderId;
    private Long userId;
    private Long restaurantId;
    private Long deliveryAddressId;
    private BigDecimal amount;
    private String gatewayPaymentId;
    private UUID originalEventId;
}
