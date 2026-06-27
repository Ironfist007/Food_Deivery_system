package com.fooddelivery.common.events;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.util.UUID;

@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class OrderCancelledEvent extends BaseEvent {

    public enum CancelReason { INVENTORY_FAILED, PAYMENT_FAILED, USER_CANCELLED, RESTAURANT_CANCELLED }

    private Long orderId;
    private Long userId;
    private Long restaurantId;
    private CancelReason reason;
    private String details;
    private UUID originalEventId;
}
