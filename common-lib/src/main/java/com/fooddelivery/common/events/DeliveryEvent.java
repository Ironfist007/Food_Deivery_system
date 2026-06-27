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
public class DeliveryEvent extends BaseEvent {

    public enum DeliveryStatus { ASSIGNED, STARTED, COMPLETED }

    private Long orderId;
    private Long userId;
    private Long driverId;
    private String driverName;
    private String driverPhone;
    private DeliveryStatus deliveryStatus;
    private Integer estimatedMinutes;
    private BigDecimal driverLat;
    private BigDecimal driverLng;
    private UUID originalEventId;
}
