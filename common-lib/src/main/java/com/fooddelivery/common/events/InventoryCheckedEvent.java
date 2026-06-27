package com.fooddelivery.common.events;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class InventoryCheckedEvent extends BaseEvent {

    private Long orderId;
    private Long userId;
    private Long restaurantId;
    private BigDecimal amount;
    private Long deliveryAddressId;
    private List<OrderCreatedEvent.OrderItem> items;

    /** Reference back to the original OrderCreatedEvent for correlation. */
    private UUID originalEventId;
}
